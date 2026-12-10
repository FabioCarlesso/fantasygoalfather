package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.ingestao.QuotaGuard.Prioridade;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Cliente da API-Football com cache bruto e guarda de cota. Regra geral: a API é consultada uma única
 * vez por dado; enquanto a resposta guardada estiver dentro da validade, ela é usada sem requisição.
 * <ul>
 *   <li>Só respostas 2xx sem {@code errors} são gravadas em {@code api_resposta}.</li>
 *   <li>Toda chamada real passa pelo {@link QuotaGuard} (cota diária, reserva e intervalo mínimo).</li>
 *   <li>HTTP 429 (limite por minuto): espera e tenta de novo; persistindo, adia o job.</li>
 *   <li>Sem {@code API_FOOTBALL_KEY} (dev local), usa o cache mesmo vencido.</li>
 * </ul>
 */
@Component
public class ApiFootballCliente {

    private static final Logger log = LoggerFactory.getLogger(ApiFootballCliente.class);

    private final ApiFootballHttp http;
    private final ApiRespostaCache cache;
    private final QuotaGuard quota;
    private final ApiFootballProperties props;
    private final ObjectMapper json;

    ApiFootballCliente(ApiFootballHttp http, ApiRespostaCache cache, QuotaGuard quota, ApiFootballProperties props,
            ObjectMapper json) {
        this.http = http;
        this.cache = cache;
        this.quota = quota;
        this.props = props;
        this.json = json;
    }

    /**
     * Busca {@code /<endpoint>?<parametros>}, do cache se a resposta guardada tem menos que {@code validade}.
     *
     * @throws CotaEsgotadaException se não há cota para a chamada (o chamador adia)
     * @throws ApiFootballException se a API responde com erro
     */
    public JsonNode get(String endpoint, Map<String, String> parametros, Duration validade, Prioridade prioridade) {
        String chave = canonico(parametros);
        Optional<ApiRespostaCache.Entrada> guardada = cache.buscar(endpoint, chave);
        if (guardada.isPresent() && guardada.get().buscadoEm().plus(validade).isAfter(Instant.now())) {
            log.debug("API-Football /{}?{} servido do cache", endpoint, chave);
            return ler(guardada.get().corpo());
        }
        if (!props.temChave()) {
            if (guardada.isPresent()) {
                log.warn("API_FOOTBALL_KEY ausente: usando o cache vencido de /{}?{}", endpoint, chave);
                return ler(guardada.get().corpo());
            }
            throw new ApiFootballException("API_FOOTBALL_KEY ausente e /" + endpoint + "?" + chave + " fora do cache");
        }
        return buscarNaApi(endpoint, parametros, chave, prioridade);
    }

    /** Resposta guardada no cache bruto e quando foi buscada. */
    public record Guardada(JsonNode corpo, Instant buscadoEm) {
    }

    /** Lê só do cache bruto, sem nunca chamar a API (ex.: reprocessar a conversão de scouts). */
    public Optional<Guardada> doCache(String endpoint, Map<String, String> parametros) {
        return cache.buscar(endpoint, canonico(parametros))
                .map(e -> new Guardada(ler(e.corpo()), e.buscadoEm()));
    }

    /** Se há chave da API configurada (sem ela, nenhuma chamada real é feita). */
    public boolean temChave() {
        return props.temChave();
    }

    private JsonNode buscarNaApi(String endpoint, Map<String, String> parametros, String chave, Prioridade prioridade) {
        ApiFootballProperties.Cota cota = props.cota();
        int tentativas = Math.max(1, cota.tentativas429());
        for (int tentativa = 1; ; tentativa++) {
            quota.reservar(prioridade);
            ApiFootballHttp.Resposta resposta = http.get(endpoint, parametros);
            if (resposta.restantesHoje() != null) {
                quota.registrarRestantes(resposta.restantesHoje());
            }
            boolean limitePorMinuto = resposta.status() == 429;
            JsonNode corpo = null;
            if (!limitePorMinuto) {
                if (resposta.status() < 200 || resposta.status() > 299) {
                    throw new ApiFootballException("API-Football respondeu HTTP " + resposta.status() + " em /"
                            + endpoint + "?" + chave);
                }
                corpo = ler(resposta.corpo());
                JsonNode erros = corpo.path("errors");
                if (!erros.isEmpty()) {
                    if (erros.has("requests")) {
                        quota.esgotarHoje();
                        throw new CotaEsgotadaException("API-Football: cota do dia esgotada (" + erros + ")");
                    }
                    limitePorMinuto = erros.has("rateLimit");
                    if (!limitePorMinuto) {
                        throw new ApiFootballException("API-Football respondeu com erro em /" + endpoint + "?"
                                + chave + ": " + erros);
                    }
                }
            }
            if (limitePorMinuto) {
                if (tentativa >= tentativas) {
                    throw new CotaEsgotadaException("API-Football: limite por minuto persistiu após "
                            + tentativas + " tentativas em /" + endpoint);
                }
                Duration espera = cota.espera429().multipliedBy(tentativa);
                log.warn("API-Football: limite por minuto (429) em /{}; nova tentativa em {}s", endpoint,
                        espera.toSeconds());
                QuotaGuard.dormir(espera);
                continue;
            }
            cache.gravar(endpoint, chave, resposta.corpo(), Instant.now());
            log.info("API-Football /{}?{} buscado ({} requisições hoje)", endpoint, chave, quota.consumoHoje());
            return corpo;
        }
    }

    /** Parâmetros em ordem alfabética, no formato de query string: a chave do cache. */
    static String canonico(Map<String, String> parametros) {
        return new TreeMap<>(parametros).entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("&"));
    }

    private JsonNode ler(String corpo) {
        try {
            return json.readTree(corpo);
        } catch (JsonProcessingException e) {
            throw new ApiFootballException("Resposta da API-Football não é um JSON válido", e);
        }
    }
}
