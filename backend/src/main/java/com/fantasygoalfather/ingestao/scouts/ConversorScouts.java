package com.fantasygoalfather.ingestao.scouts;

import com.fantasygoalfather.ingestao.ApiFootballProvider;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Converte as estatísticas da API-Football ({@code fixtures/players} e, quando há gol contra,
 * {@code fixtures/events}) nos scouts do Cartola, conforme a tabela de docs/API-FOOTBALL.md. Puro: não
 * conhece banco nem HTTP; recebe o JSON bruto (como está no cache {@code api_resposta}) e devolve scouts por
 * jogador, com os IDs do fornecedor.
 *
 * <ul>
 *   <li>FT não existe na API: as finalizações na trave entram em FD (chutes no gol − gols) ou FF.</li>
 *   <li>DE, GS e DP só para goleiro (posição GOL no nosso catálogo ou "G" na partida).</li>
 *   <li>GC vem dos eventos ({@code type=Goal}, {@code detail=Own Goal}), atribuído pelo id do jogador.</li>
 *   <li>SG é calculado: posição GOL/LAT/ZAG do <b>nosso</b> catálogo (a API não separa LAT de ZAG), entrou
 *   em campo, jogou ao menos os minutos mínimos ({@code config_jogo.minutos_minimos_sg}) e o time não
 *   sofreu gol.</li>
 *   <li>Entrou em campo: {@code games.minutes > 0}. Quem não entrou também sai na lista (cartão no banco
 *   conta, docs/REGRAS.md).</li>
 *   <li>V (vitória do técnico) não sai daqui: técnicos não vêm em {@code fixtures/players} nem nos
 *   elencos da API. Ele sai do placar da partida, no cálculo da rodada (#18).</li>
 * </ul>
 */
public final class ConversorScouts {

    /** Posições que podem ganhar SG (docs/REGRAS.md). */
    public static final Set<String> POSICOES_SG = Set.of("GOL", "LAT", "ZAG");

    /** Jogador listado em {@code fixtures/players}, antes da conversão. */
    public record JogadorApi(String idAtleta, String nome, String fotoUrl, String idClube, String nomeClube,
            String posicaoApi) {

        /** Posição do jogo deduzida da letra da API (G/D/M/F → GOL/ZAG/MEI/ATA), ou nulo. */
        public String posicaoProvisoria() {
            return ApiFootballProvider.posicao(posicaoApi);
        }
    }

    /**
     * Scouts de um jogador na partida.
     *
     * @param idAtleta id do jogador na API-Football
     * @param idClube id do clube na API-Football
     * @param minutos minutos em campo, ou nulo quando a API não informa (reserva que não entrou)
     * @param scouts só os códigos com quantidade &gt; 0
     */
    public record ScoutsJogador(String idAtleta, String idClube, Integer minutos, boolean entrouEmCampo,
            Map<String, Integer> scouts) {

        public ScoutsJogador {
            scouts = Map.copyOf(scouts);
        }

        public int quantidade(String codigo) {
            return scouts.getOrDefault(codigo, 0);
        }
    }

    /**
     * Resultado da conversão de uma partida.
     *
     * @param eventosNecessarios o placar indica gol contra (placar do time &gt; soma dos gols dos jogadores)
     * @param eventosAusentes os eventos eram necessários e não foram informados: os GC estão faltando
     * @param avisos inconsistências encontradas (gol contra de jogador fora da lista, jogador sem id...)
     */
    public record Resultado(List<ScoutsJogador> jogadores, boolean eventosNecessarios, boolean eventosAusentes,
            List<String> avisos) {
    }

    private ConversorScouts() {
    }

    /** Jogadores listados em {@code fixtures/players} (titulares e reservas), sem os que vêm sem id. */
    public static List<JogadorApi> jogadores(JsonNode fixturesPlayers) {
        List<JogadorApi> lista = new ArrayList<>();
        for (JsonNode time : fixturesPlayers.path("response")) {
            String idClube = texto(time.path("team").path("id"));
            String nomeClube = texto(time.path("team").path("name"));
            for (JsonNode item : time.path("players")) {
                String id = idAtleta(item);
                if (id == null) {
                    continue;
                }
                JsonNode jogador = item.path("player");
                lista.add(new JogadorApi(id, texto(jogador.path("name")), texto(jogador.path("photo")), idClube,
                        nomeClube, texto(estatisticas(item).path("games").path("position"))));
            }
        }
        return lista;
    }

    /**
     * Se é preciso buscar {@code fixtures/events}: só quando o placar de algum time é maior que a soma de
     * {@code goals.total} dos jogadores dele, o que indica gol contra a favor (docs/API-FOOTBALL.md).
     *
     * @param golsPorClube gols marcados por clube na partida (id do clube na API → placar)
     */
    public static boolean precisaDeEventos(JsonNode fixturesPlayers, Map<String, Integer> golsPorClube) {
        for (JsonNode time : fixturesPlayers.path("response")) {
            Integer placar = golsPorClube.get(texto(time.path("team").path("id")));
            if (placar == null) {
                continue;
            }
            int gols = 0;
            for (JsonNode item : time.path("players")) {
                gols += inteiro(estatisticas(item).path("goals").path("total"));
            }
            if (placar > gols) {
                return true;
            }
        }
        return false;
    }

    /**
     * Converte a partida.
     *
     * @param fixturesPlayers resposta de {@code fixtures/players}
     * @param fixturesEvents resposta de {@code fixtures/events}, ou nulo se não foi buscada
     * @param golsPorClube gols marcados por clube (id do clube na API → placar); sem o placar não há SG
     * @param posicaoNoCatalogo posição (GOL, LAT, ZAG, MEI, ATA) do jogador no nosso catálogo pelo id da API;
     *        nulo = usa a letra da API (G/D/M/F)
     * @param minutosMinimosSg minutos mínimos para o SG (1 = basta entrar em campo)
     */
    public static Resultado converter(JsonNode fixturesPlayers, JsonNode fixturesEvents,
            Map<String, Integer> golsPorClube, Function<String, String> posicaoNoCatalogo, int minutosMinimosSg) {
        List<String> avisos = new ArrayList<>();
        boolean eventosNecessarios = precisaDeEventos(fixturesPlayers, golsPorClube);
        Map<String, Integer> golsContra = fixturesEvents == null ? Map.of() : golsContra(fixturesEvents);
        Map<String, String> clubeDoJogador = new HashMap<>();
        List<ScoutsJogador> jogadores = new ArrayList<>();

        for (JsonNode time : fixturesPlayers.path("response")) {
            String idClube = texto(time.path("team").path("id"));
            Integer sofridos = golsSofridos(idClube, golsPorClube);
            for (JsonNode item : time.path("players")) {
                String id = idAtleta(item);
                if (id == null) {
                    avisos.add("Jogador sem id em " + texto(time.path("team").path("name")) + ": ignorado");
                    continue;
                }
                JsonNode est = estatisticas(item);
                String posicaoApi = texto(est.path("games").path("position"));
                String posicao = posicaoNoCatalogo == null ? null : posicaoNoCatalogo.apply(id);
                if (posicao == null) {
                    posicao = ApiFootballProvider.posicao(posicaoApi);
                }
                Integer minutos = est.path("games").path("minutes").isNumber()
                        ? est.path("games").path("minutes").asInt() : null;
                boolean entrou = minutos != null && minutos > 0;

                Map<String, Integer> sc = scoutsDasEstatisticas(est,
                        "GOL".equals(posicao) || "G".equalsIgnoreCase(posicaoApi));
                if (entrou && sofridos != null && sofridos == 0 && POSICOES_SG.contains(posicao)
                        && minutos >= Math.max(1, minutosMinimosSg)) {
                    sc.put("SG", 1);
                }
                Integer gc = golsContra.get(id);
                if (gc != null) {
                    sc.put("GC", gc);
                }
                sc.values().removeIf(v -> v == null || v <= 0);
                clubeDoJogador.put(id, idClube);
                jogadores.add(new ScoutsJogador(id, idClube, minutos, entrou, sc));
            }
        }
        golsContra.keySet().stream()
                .filter(id -> !clubeDoJogador.containsKey(id))
                .forEach(id -> avisos.add("Gol contra do jogador " + id + ", que não está em fixtures/players"));
        boolean ausentes = eventosNecessarios && fixturesEvents == null;
        if (ausentes) {
            avisos.add("O placar indica gol contra, mas os eventos não foram informados: GC ausente");
        }
        return new Resultado(List.copyOf(jogadores), eventosNecessarios, ausentes, List.copyOf(avisos));
    }

    /**
     * Scouts que saem direto de {@code statistics[0]} de um jogador (sem SG e GC). Ver a tabela de
     * docs/API-FOOTBALL.md.
     */
    static Map<String, Integer> scoutsDasEstatisticas(JsonNode est, boolean goleiro) {
        int gols = inteiro(est.path("goals").path("total"));
        int chutes = inteiro(est.path("shots").path("total"));
        int noGol = inteiro(est.path("shots").path("on"));
        Map<String, Integer> sc = new LinkedHashMap<>();
        sc.put("G", gols);
        sc.put("A", inteiro(est.path("goals").path("assists")));
        // FT não existe na API: a bola na trave fica em FD (se foi no gol) ou FF.
        sc.put("FD", Math.max(noGol - gols, 0));
        sc.put("FF", Math.max(chutes - noGol, 0));
        sc.put("FS", inteiro(est.path("fouls").path("drawn")));
        sc.put("PS", inteiro(est.path("penalty").path("won")));
        sc.put("DS", inteiro(est.path("tackles").path("total")));
        sc.put("CA", inteiro(est.path("cards").path("yellow")));
        sc.put("CV", inteiro(est.path("cards").path("red")));
        sc.put("PP", inteiro(est.path("penalty").path("missed")));
        // Grafia da API: "commited".
        sc.put("PC", inteiro(est.path("penalty").path("commited")));
        sc.put("FC", inteiro(est.path("fouls").path("committed")));
        sc.put("I", inteiro(est.path("offsides")));
        if (goleiro) {
            sc.put("DE", inteiro(est.path("goals").path("saves")));
            sc.put("DP", inteiro(est.path("penalty").path("saved")));
            sc.put("GS", inteiro(est.path("goals").path("conceded")));
        }
        return sc;
    }

    /** Gols contra por jogador (id da API), a partir de {@code fixtures/events}. */
    static Map<String, Integer> golsContra(JsonNode fixturesEvents) {
        Map<String, Integer> porJogador = new HashMap<>();
        for (JsonNode evento : fixturesEvents.path("response")) {
            if ("Goal".equalsIgnoreCase(texto(evento.path("type")))
                    && "Own Goal".equalsIgnoreCase(texto(evento.path("detail")))) {
                String id = texto(evento.path("player").path("id"));
                if (id != null) {
                    porJogador.merge(id, 1, Integer::sum);
                }
            }
        }
        return porJogador;
    }

    private static Integer golsSofridos(String idClube, Map<String, Integer> golsPorClube) {
        if (idClube == null || golsPorClube.size() != 2 || !golsPorClube.containsKey(idClube)) {
            return null;
        }
        for (Map.Entry<String, Integer> e : golsPorClube.entrySet()) {
            if (!e.getKey().equals(idClube)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static String idAtleta(JsonNode item) {
        JsonNode id = item.path("player").path("id");
        return id.isNumber() && id.asLong() > 0 ? id.asText() : null;
    }

    private static JsonNode estatisticas(JsonNode item) {
        return item.path("statistics").path(0);
    }

    private static String texto(JsonNode valor) {
        return valor.isMissingNode() || valor.isNull() ? null : valor.asText();
    }

    private static int inteiro(JsonNode valor) {
        return valor.isNumber() ? valor.asInt() : 0;
    }
}
