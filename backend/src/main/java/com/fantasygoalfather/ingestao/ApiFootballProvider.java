package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.ingestao.QuotaGuard.Prioridade;
import com.fasterxml.jackson.databind.JsonNode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * {@link ProvedorDados} da API-Football (v3). Cada método é uma chamada (servida do cache bruto
 * enquanto válida, conforme {@code app.api-football.validade.*}):
 * <ul>
 *   <li>clubes: {@code /teams?league=L&season=S}</li>
 *   <li>elenco: {@code /players/squads?team=T}</li>
 *   <li>tabela inteira: {@code /fixtures?league=L&season=S}, com {@code round = "Regular Season - N"}</li>
 * </ul>
 */
@Component
public class ApiFootballProvider implements ProvedorDados {

    private static final Logger log = LoggerFactory.getLogger(ApiFootballProvider.class);
    private static final Pattern RODADA = Pattern.compile("Regular Season - (\\d+)");
    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");

    private final ApiFootballCliente api;
    private final ApiFootballProperties props;

    public ApiFootballProvider(ApiFootballCliente api, ApiFootballProperties props) {
        this.api = api;
        this.props = props;
    }

    @Override
    public Provedor provedor() {
        return Provedor.API_FOOTBALL;
    }

    @Override
    public List<ClubeExterno> clubes(int temporada) {
        JsonNode corpo = api.get("teams", Map.of("league", liga(), "season", String.valueOf(temporada)),
                props.validade().clubes(), Prioridade.SINCRONIZACAO);
        List<ClubeExterno> clubes = new ArrayList<>();
        for (JsonNode item : corpo.path("response")) {
            JsonNode time = item.path("team");
            clubes.add(clube(time.path("id").asText(), time.path("name").asText(), texto(time, "code"),
                    texto(time, "logo")));
        }
        return clubes;
    }

    @Override
    public List<AtletaExterno> elenco(String idClube) {
        JsonNode corpo = api.get("players/squads", Map.of("team", idClube),
                props.validade().elencosEm(MonthDay.now(FUSO_BRASIL)), Prioridade.SINCRONIZACAO);
        List<AtletaExterno> atletas = new ArrayList<>();
        for (JsonNode item : corpo.path("response")) {
            for (JsonNode jogador : item.path("players")) {
                atletas.add(new AtletaExterno(jogador.path("id").asText(), jogador.path("name").asText(),
                        posicao(texto(jogador, "position")), texto(jogador, "photo")));
            }
        }
        return atletas;
    }

    @Override
    public List<PartidaExterna> partidas(int temporada) {
        JsonNode corpo = api.get("fixtures", Map.of("league", liga(), "season", String.valueOf(temporada)),
                props.validade().tabela(), Prioridade.SINCRONIZACAO);
        return partidas(corpo);
    }

    /**
     * Partidas de uma rodada: {@code /fixtures?league=L&season=S&round=Regular Season - N}, uma requisição para
     * as 10 partidas (status, data e placar), servida do cache enquanto tiver menos que {@code validade}. Usada
     * pelo ciclo da rodada (#18) para saber quais partidas já terminaram sem esperar a sincronização diária.
     */
    public List<PartidaExterna> partidasDaRodada(int temporada, int rodada, Duration validade,
            Prioridade prioridade) {
        JsonNode corpo = api.get("fixtures", Map.of("league", liga(), "season", String.valueOf(temporada),
                "round", "Regular Season - " + rodada), validade, prioridade);
        return partidas(corpo).stream().filter(p -> p.rodada() == rodada).toList();
    }

    private List<PartidaExterna> partidas(JsonNode corpo) {
        List<PartidaExterna> partidas = new ArrayList<>();
        for (JsonNode item : corpo.path("response")) {
            JsonNode fixture = item.path("fixture");
            String round = item.path("league").path("round").asText();
            Matcher m = RODADA.matcher(round);
            if (!m.matches()) {
                log.warn("Partida {} ignorada: rodada '{}' fora da fase de pontos corridos",
                        fixture.path("id").asText(), round);
                continue;
            }
            JsonNode casa = item.path("teams").path("home");
            JsonNode visitante = item.path("teams").path("away");
            String data = texto(fixture, "date");
            partidas.add(new PartidaExterna(
                    fixture.path("id").asText(),
                    Integer.parseInt(m.group(1)),
                    clube(casa.path("id").asText(), casa.path("name").asText(), null, texto(casa, "logo")),
                    clube(visitante.path("id").asText(), visitante.path("name").asText(), null,
                            texto(visitante, "logo")),
                    data == null ? null : OffsetDateTime.parse(data),
                    status(fixture.path("status").path("short").asText()),
                    inteiro(item.path("goals").path("home")),
                    inteiro(item.path("goals").path("away"))));
        }
        return partidas;
    }

    /**
     * Converte o status curto da API (fixture.status.short) para o status da partida.
     * Ver https://www.api-football.com/documentation-v3#tag/Fixtures (Status).
     */
    static StatusPartida status(String curto) {
        return switch (curto == null ? "" : curto) {
            case "TBD", "NS" -> StatusPartida.AGENDADA;
            case "1H", "HT", "2H", "ET", "BT", "P", "SUSP", "INT", "LIVE" -> StatusPartida.EM_ANDAMENTO;
            case "FT", "AET", "PEN", "AWD", "WO" -> StatusPartida.ENCERRADA;
            case "PST" -> StatusPartida.ADIADA;
            case "CANC", "ABD" -> StatusPartida.CANCELADA;
            default -> {
                log.warn("Status de partida desconhecido na API-Football: '{}'; usando AGENDADA", curto);
                yield StatusPartida.AGENDADA;
            }
        };
    }

    /**
     * Posição provisória a partir da API, que só distingue goleiro, defensor, meia e atacante
     * ({@code players/squads} traz o nome; {@code fixtures/players}, a letra). Defensor vira ZAG: a
     * distinção LAT x ZAG vem da importação do Cartola (#15) ou da classificação manual.
     */
    public static String posicao(String posicaoApi) {
        if (posicaoApi == null) {
            return null;
        }
        return switch (posicaoApi.trim().toUpperCase(Locale.ROOT)) {
            case "G", "GOALKEEPER" -> "GOL";
            case "D", "DEFENDER" -> "ZAG";
            case "M", "MIDFIELDER" -> "MEI";
            case "F", "ATTACKER" -> "ATA";
            default -> null;
        };
    }

    /** Abreviação de até 5 letras: o código da API ou, sem ele, as 3 primeiras letras do nome. */
    static String abreviacao(String codigo, String nome) {
        if (codigo != null && !codigo.isBlank()) {
            String limpo = codigo.trim().toUpperCase(Locale.ROOT);
            return limpo.length() > 5 ? limpo.substring(0, 5) : limpo;
        }
        String letras = Normalizer.normalize(nome == null ? "" : nome, Normalizer.Form.NFD)
                .replaceAll("[^A-Za-z]", "")
                .toUpperCase(Locale.ROOT);
        if (letras.isEmpty()) {
            return "???";
        }
        return letras.length() > 3 ? letras.substring(0, 3) : letras;
    }

    private static ClubeExterno clube(String id, String nome, String codigo, String escudo) {
        return new ClubeExterno(id, nome, abreviacao(codigo, nome), escudo);
    }

    private String liga() {
        return String.valueOf(props.liga());
    }

    private static String texto(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        return valor.isMissingNode() || valor.isNull() ? null : valor.asText();
    }

    private static Integer inteiro(JsonNode valor) {
        return valor.isNumber() ? valor.asInt() : null;
    }
}
