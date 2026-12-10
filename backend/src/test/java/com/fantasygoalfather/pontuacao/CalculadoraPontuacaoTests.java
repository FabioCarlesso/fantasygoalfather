package com.fantasygoalfather.pontuacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fantasygoalfather.pontuacao.RegrasPontuacao.PesoScout;
import com.fantasygoalfather.regras.PartidaForaDaJanela;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Casos de borda do motor, com regras montadas à mão (sem banco). */
class CalculadoraPontuacaoTests {

    private static final Set<String> JOGADORES = Set.of("GOL", "LAT", "ZAG", "MEI", "ATA");

    private static RegrasPontuacao regras(int minutosMinimosSg, PartidaForaDaJanela foraDaJanela) {
        Map<String, PesoScout> pesos = new LinkedHashMap<>();
        pesos.put("G", new PesoScout("G", new BigDecimal("8.00"), JOGADORES));
        pesos.put("CA", new PesoScout("CA", new BigDecimal("-1.00"), JOGADORES));
        pesos.put("SG", new PesoScout("SG", new BigDecimal("5.00"), Set.of("GOL", "LAT", "ZAG")));
        pesos.put("DE", new PesoScout("DE", new BigDecimal("1.30"), Set.of("GOL")));
        pesos.put("V", new PesoScout("V", new BigDecimal("1.00"), Set.of("TEC")));
        return new RegrasPontuacao(pesos, new BigDecimal("1.50"), minutosMinimosSg, foraDaJanela);
    }

    private final CalculadoraPontuacao calculadora =
            new CalculadoraPontuacao(regras(1, PartidaForaDaJanela.INVALIDA));

    @Test
    void somaScoutVezesPesoSoDasPosicoesAplicaveis() {
        ScoutsAtleta goleiro = new ScoutsAtleta(1, "GOL", Map.of("G", 1, "SG", 1, "DE", 3), true);
        ScoutsAtleta atacante = new ScoutsAtleta(2, "ATA", Map.of("G", 1, "SG", 1, "DE", 3), true);

        assertThat(calculadora.pontosAtleta(goleiro)).isEqualByComparingTo("16.90");
        assertThat(calculadora.pontosAtleta(atacante)).isEqualByComparingTo("8.00");
    }

    @Test
    void scoutSemRegraNaTemporadaEIgnorado() {
        ScoutsAtleta atleta = new ScoutsAtleta(1, "MEI", Map.of("G", 1, "XYZ", 4), true);

        assertThat(calculadora.pontosAtleta(atleta)).isEqualByComparingTo("8.00");
    }

    @Test
    void quemNaoEntrouNaoGanhaSgMasPerdePeloCartaoNoBanco() {
        ScoutsAtleta noBanco = new ScoutsAtleta(1, "ZAG", Map.of("SG", 1, "CA", 1), false);

        assertThat(calculadora.pontosAtleta(noBanco)).isEqualByComparingTo("-1.00");
    }

    @Test
    void sgExigeOsMinutosMinimosQuandoOFornecedorInformaOsMinutos() {
        CalculadoraPontuacao exigente = new CalculadoraPontuacao(regras(45, PartidaForaDaJanela.INVALIDA));

        assertThat(exigente.pontosAtleta(new ScoutsAtleta(1, "LAT", Map.of("SG", 1), true, 30)))
                .isEqualByComparingTo("0");
        assertThat(exigente.pontosAtleta(new ScoutsAtleta(1, "LAT", Map.of("SG", 1), true, 45)))
                .isEqualByComparingTo("5.00");
        assertThat(exigente.pontosAtleta(new ScoutsAtleta(1, "LAT", Map.of("SG", 1), true)))
                .as("sem minutos informados, basta ter entrado").isEqualByComparingTo("5.00");
    }

    @Test
    void tecnicoDivideASomaDoClubePor11EArredondaA2Casas() {
        List<ScoutsAtleta> jogadores = List.of(
                new ScoutsAtleta(1, "ATA", Map.of("G", 2), true),
                new ScoutsAtleta(2, "MEI", Map.of("CA", 1), true),
                new ScoutsAtleta(3, "ZAG", Map.of("CA", 1), false));
        ScoutsAtleta tecnico = new ScoutsAtleta(9, "TEC", Map.of("V", 1), true);

        // (16 − 1 − 1) ÷ 11 = 1,2727... → 1,27; + vitória 1,0.
        assertThat(calculadora.pontosTecnico(tecnico, jogadores)).isEqualByComparingTo("2.27");
        assertThat(calculadora.pontosTecnico(new ScoutsAtleta(9, "TEC", Map.of(), true), jogadores))
                .isEqualByComparingTo("1.27");
    }

    @Test
    void partidaForaDaJanelaZeraOClubeQuandoInvalida() {
        List<ScoutsAtleta> clube = List.of(
                new ScoutsAtleta(1, "ATA", Map.of("G", 2), true),
                new ScoutsAtleta(9, "TEC", Map.of("V", 1), true));

        assertThat(calculadora.pontuarClube(clube, false).values())
                .allSatisfy(p -> assertThat(p).isEqualByComparingTo("0"));

        CalculadoraPontuacao valida = new CalculadoraPontuacao(regras(1, PartidaForaDaJanela.VALIDA));
        Map<Long, BigDecimal> pontos = valida.pontuarClube(clube, false);
        assertThat(pontos.get(1L)).isEqualByComparingTo("16.00");
        assertThat(pontos.get(9L)).isEqualByComparingTo("2.45");
    }

    @Test
    void timeSomaTitularesMaisBonusDoCapitao() {
        Map<Long, BigDecimal> titulares = Map.of(1L, new BigDecimal("10.40"), 2L, new BigDecimal("3.20"),
                3L, new BigDecimal("-1.00"));

        assertThat(calculadora.pontosTime(titulares, 1L)).isEqualByComparingTo("17.80");
        assertThat(calculadora.pontosTime(titulares, null)).isEqualByComparingTo("12.60");
    }

    @Test
    void capitaoQueNaoJogouNaoRendeBonusECapitaoForaDoTimeEErro() {
        Map<Long, BigDecimal> titulares = Map.of(1L, BigDecimal.ZERO, 2L, new BigDecimal("3.20"));

        assertThat(calculadora.pontosTime(titulares, 1L)).isEqualByComparingTo("3.20");
        assertThatThrownBy(() -> calculadora.pontosTime(titulares, 99L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
