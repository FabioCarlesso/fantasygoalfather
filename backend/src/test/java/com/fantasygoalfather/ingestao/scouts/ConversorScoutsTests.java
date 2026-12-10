package com.fantasygoalfather.ingestao.scouts;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.ingestao.ApiFootballFalso;
import com.fantasygoalfather.ingestao.scouts.ConversorScouts.Resultado;
import com.fantasygoalfather.ingestao.scouts.ConversorScouts.ScoutsJogador;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/**
 * Conversor de scouts com as respostas reais do spike (#6) da rodada 1 de 2024. O esperado
 * ({@code scouts_esperados_spike.json}) foi gerado pela implementação de referência
 * ({@code scripts/spike_api_football.py}, {@code para_scouts}) para quem entrou em campo.
 */
class ConversorScoutsTests {

    private static final ObjectMapper JSON = new ObjectMapper();
    /** Placar real da rodada 1 (fixtures_71_2024.json), por id do clube na API. */
    private static final Map<String, Map<String, Integer>> PLACAR = Map.of(
            "1180355", Map.of("119", 2, "118", 1),
            "1180358", Map.of("124", 2, "794", 2),
            "1180364", Map.of("140", 1, "152", 1));

    @ParameterizedTest
    @ValueSource(strings = {"1180355", "1180358", "1180364"})
    void reproduzAImplementacaoDeReferenciaDoSpike(String partida) throws Exception {
        Map<String, Map<String, Integer>> esperado = JSON.convertValue(
                JSON.readTree(ApiFootballFalso.fixture("scouts_esperados_spike.json")).path(partida),
                new TypeReference<>() {
                });

        Resultado resultado = ConversorScouts.converter(jogadores(partida), eventos(partida), PLACAR.get(partida),
                null, 1);

        Map<String, Map<String, Integer>> emCampo = resultado.jogadores().stream()
                .filter(ScoutsJogador::entrouEmCampo)
                .collect(Collectors.toMap(ScoutsJogador::idAtleta, ScoutsJogador::scouts));
        assertThat(emCampo).isEqualTo(esperado);
        // Titulares e reservas (23 por time), inclusive quem não entrou.
        assertThat(resultado.jogadores()).hasSize(46);
        assertThat(resultado.eventosNecessarios()).isFalse();
        assertThat(resultado.avisos()).isEmpty();
    }

    @Test
    void scoutsDeUmJogadorConferemComAsEstatisticas() throws Exception {
        Resultado resultado = ConversorScouts.converter(jogadores("1180355"), null, PLACAR.get("1180355"), null, 1);

        // Fernando (Internacional): gol, 2 desarmes, 2 faltas cometidas e amarelo.
        ScoutsJogador fernando = jogador(resultado, "452");
        assertThat(fernando.scouts()).containsExactlyInAnyOrderEntriesOf(
                Map.of("G", 1, "DS", 2, "FC", 2, "CA", 1));
        assertThat(fernando.entrouEmCampo()).isTrue();
        assertThat(fernando.idClube()).isEqualTo("119");
        // Goleiro do Bahia: defesas e gols sofridos só para goleiro.
        assertThat(jogador(resultado, "10298").scouts()).containsExactlyInAnyOrderEntriesOf(
                Map.of("DE", 7, "GS", 2));
        // FT não existe na API e nunca é gerado.
        assertThat(resultado.jogadores()).allSatisfy(j -> assertThat(j.scouts()).doesNotContainKey("FT"));
    }

    @Test
    void finalizacaoNaTraveEntraComoFinalizacaoDefendida() throws Exception {
        JsonNode est = JSON.readTree("""
                {"goals":{"total":1},"shots":{"total":5,"on":3},"cards":{"yellow":0,"red":0},
                 "penalty":{"won":1,"commited":1,"missed":1,"saved":null},"offsides":2}
                """);

        Map<String, Integer> sc = ConversorScouts.scoutsDasEstatisticas(est, false);

        assertThat(sc).containsEntry("G", 1).containsEntry("FD", 2).containsEntry("FF", 2)
                .containsEntry("PS", 1).containsEntry("PC", 1).containsEntry("PP", 1).containsEntry("I", 2)
                .doesNotContainKeys("FT", "DE", "DP", "GS");
    }

    @Test
    void cartaoNoBancoContaSemEntrarEmCampo() throws Exception {
        Resultado resultado = ConversorScouts.converter(jogadores("1180358"), null, PLACAR.get("1180358"), null, 1);

        // Guga (Fluminense) levou amarelo sem entrar.
        ScoutsJogador guga = jogador(resultado, "9874");
        assertThat(guga.entrouEmCampo()).isFalse();
        assertThat(guga.minutos()).isNull();
        assertThat(guga.scouts()).isEqualTo(Map.of("CA", 1));
    }

    @Test
    void sgPelaPosicaoDoCatalogoMinutosMinimosEPlacar() throws Exception {
        // Criciuma (140) sem sofrer gol; Juventude (152) sofreu 1.
        Map<String, Integer> placar = Map.of("140", 1, "152", 0);
        Map<String, String> catalogo = Map.of(
                "10340", "LAT", // Marcelo Hermes: "D" na API, LAT no catálogo
                "9484", "MEI"); // Rodrigo Fagundes: "D" na API, mas MEI no catálogo → sem SG
        Function<String, String> posicao = catalogo::get;

        Resultado resultado = ConversorScouts.converter(jogadores("1180364"), null, placar, posicao, 45);

        assertThat(jogador(resultado, "9410").quantidade("SG")).isEqualTo(1); // goleiro, 90'
        assertThat(jogador(resultado, "10340").quantidade("SG")).isEqualTo(1); // LAT, 90'
        assertThat(jogador(resultado, "135136").quantidade("SG")).isEqualTo(1); // D → ZAG, 78'
        assertThat(jogador(resultado, "9484").quantidade("SG")).isZero(); // MEI no catálogo
        assertThat(jogador(resultado, "2424").quantidade("SG")).isZero(); // D, só 11' (< 45)
        assertThat(jogador(resultado, "9904").quantidade("SG")).isZero(); // goleiro reserva, não entrou
        assertThat(jogador(resultado, "9461").quantidade("SG")).isZero(); // meia
        assertThat(jogador(resultado, "31384").quantidade("SG")).isZero(); // goleiro do Juventude sofreu gol

        // Com 1 minuto mínimo (basta entrar), o defensor de 11' também ganha.
        Resultado basta = ConversorScouts.converter(jogadores("1180364"), null, placar, posicao, 1);
        assertThat(jogador(basta, "2424").quantidade("SG")).isEqualTo(1);
    }

    @Test
    void semPlacarNaoHaSg() throws Exception {
        Resultado resultado = ConversorScouts.converter(jogadores("1180364"), null, Map.of(), null, 1);

        assertThat(resultado.jogadores()).allSatisfy(j -> assertThat(j.scouts()).doesNotContainKey("SG"));
        assertThat(resultado.eventosNecessarios()).isFalse();
    }

    @Test
    void golContraVemDosEventosEDoPlacar() throws Exception {
        // Criciuma 2 x 1 Juventude, mas os jogadores do Criciuma só marcaram 1: houve gol contra a favor.
        Map<String, Integer> placar = Map.of("140", 2, "152", 1);
        JsonNode eventos = JSON.readTree("""
                {"response":[
                  {"type":"Goal","detail":"Normal Goal","team":{"id":140},"player":{"id":9726}},
                  {"type":"Goal","detail":"Own Goal","team":{"id":140},"player":{"id":70368}},
                  {"type":"Card","detail":"Yellow Card","team":{"id":152},"player":{"id":70368}}
                ]}
                """);

        assertThat(ConversorScouts.precisaDeEventos(jogadores("1180364"), placar)).isTrue();
        assertThat(ConversorScouts.precisaDeEventos(jogadores("1180364"), PLACAR.get("1180364"))).isFalse();

        Resultado comEventos = ConversorScouts.converter(jogadores("1180364"), eventos, placar, null, 1);
        assertThat(comEventos.eventosNecessarios()).isTrue();
        assertThat(comEventos.eventosAusentes()).isFalse();
        assertThat(jogador(comEventos, "70368").quantidade("GC")).isEqualTo(1);
        assertThat(jogador(comEventos, "9726").quantidade("GC")).isZero();

        Resultado semEventos = ConversorScouts.converter(jogadores("1180364"), null, placar, null, 1);
        assertThat(semEventos.eventosAusentes()).isTrue();
        assertThat(semEventos.avisos()).anyMatch(a -> a.contains("GC"));
        assertThat(jogador(semEventos, "70368").quantidade("GC")).isZero();
    }

    @Test
    void listaOsJogadoresComAPosicaoProvisoria() throws Exception {
        var lista = ConversorScouts.jogadores(jogadores("1180364"));

        assertThat(lista).hasSize(46);
        var alisson = lista.stream().filter(j -> j.idAtleta().equals("9410")).findFirst().orElseThrow();
        assertThat(alisson.nome()).isEqualTo("Alisson");
        assertThat(alisson.idClube()).isEqualTo("140");
        assertThat(alisson.posicaoProvisoria()).isEqualTo("GOL");
    }

    private static ScoutsJogador jogador(Resultado resultado, String id) {
        return resultado.jogadores().stream().filter(j -> j.idAtleta().equals(id)).findFirst().orElseThrow();
    }

    private static JsonNode jogadores(String partida) throws Exception {
        return JSON.readTree(ApiFootballFalso.fixture("fixture_" + partida + "_players.json"));
    }

    private static JsonNode eventos(String partida) throws Exception {
        return JSON.readTree(ApiFootballFalso.fixture("fixture_" + partida + "_events.json"));
    }
}
