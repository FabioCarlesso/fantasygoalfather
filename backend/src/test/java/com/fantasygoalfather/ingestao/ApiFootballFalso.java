package com.fantasygoalfather.ingestao;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;

/**
 * Transporte falso da API-Football: responde com as fixtures de {@code src/test/resources/api-football/}
 * (respostas reais do spike, enxugadas ou completas, como as estatísticas de 3 partidas, e elencos escritos à mão no formato da v3), sem rede. Conta as
 * chamadas por endpoint e aceita respostas roteirizadas (erro, 429, dado alterado).
 */
public class ApiFootballFalso implements ApiFootballHttp {

    /** Troca o transporte real pelo falso. Use com {@code @Import(ApiFootballFalso.Config.class)}. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        @Primary
        ApiFootballFalso apiFootballFalso() {
            return new ApiFootballFalso();
        }
    }

    private static final String ELENCO_VAZIO = """
            {"get":"players/squads","parameters":{"team":"%s"},"errors":[],"results":0,
             "paging":{"current":1,"total":1},"response":[]}
            """;

    private static final String SEM_DADOS = """
            {"get":"%s","parameters":{"fixture":"%s"},"errors":[],"results":0,
             "paging":{"current":1,"total":1},"response":[]}
            """;

    private final Map<String, Integer> chamadas = new HashMap<>();
    private final Map<String, String> corpos = new HashMap<>();
    private final Map<String, Deque<Resposta>> roteiro = new HashMap<>();

    @Override
    public synchronized Resposta get(String endpoint, Map<String, String> parametros) {
        String chave = chave(endpoint, parametros);
        chamadas.merge(chave, 1, Integer::sum);
        Deque<Resposta> fila = roteiro.get(chave);
        if (fila != null && !fila.isEmpty()) {
            return fila.poll();
        }
        String corpo = corpos.get(chave);
        if (corpo == null) {
            corpo = padrao(endpoint, parametros);
        }
        return new Resposta(200, corpo, null);
    }

    /** Passa a responder sempre com este corpo (ex.: tabela com um jogo remarcado). */
    public synchronized void responder(String endpoint, Map<String, String> parametros, String corpo) {
        corpos.put(chave(endpoint, parametros), corpo);
    }

    /** Responde com estas respostas uma vez cada, na ordem, antes de voltar ao padrão. */
    public synchronized void roteirizar(String endpoint, Map<String, String> parametros, Resposta... respostas) {
        roteiro.computeIfAbsent(chave(endpoint, parametros), k -> new ArrayDeque<>()).addAll(List.of(respostas));
    }

    public synchronized int chamadas(String endpoint, Map<String, String> parametros) {
        return chamadas.getOrDefault(chave(endpoint, parametros), 0);
    }

    public synchronized int total() {
        return chamadas.values().stream().mapToInt(Integer::intValue).sum();
    }

    public synchronized void limpar() {
        chamadas.clear();
        corpos.clear();
        roteiro.clear();
    }

    /** Conteúdo de uma fixture de {@code api-football/}. */
    public static String fixture(String arquivo) {
        try {
            return new ClassPathResource("api-football/" + arquivo).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String padrao(String endpoint, Map<String, String> p) {
        return switch (endpoint) {
            case "teams" -> fixture("teams_" + p.get("league") + "_" + p.get("season") + ".json");
            case "fixtures" -> fixture("fixtures_" + p.get("league") + "_" + p.get("season") + ".json");
            case "players/squads" -> {
                String arquivo = "squads_" + p.get("team") + ".json";
                yield new ClassPathResource("api-football/" + arquivo).exists()
                        ? fixture(arquivo)
                        : ELENCO_VAZIO.formatted(p.get("team"));
            }
            case "fixtures/players", "fixtures/events" -> {
                // Partidas sem fixture respondem vazio (a API devolve response [] quando não tem o dado).
                String arquivo = "fixture_" + p.get("fixture") + "_" + endpoint.substring("fixtures/".length())
                        + ".json";
                yield new ClassPathResource("api-football/" + arquivo).exists()
                        ? fixture(arquivo)
                        : SEM_DADOS.formatted(endpoint, p.get("fixture"));
            }
            default -> throw new IllegalArgumentException("Endpoint sem fixture: " + endpoint);
        };
    }

    private static String chave(String endpoint, Map<String, String> parametros) {
        return endpoint + "?" + ApiFootballCliente.canonico(parametros);
    }
}
