package com.fantasygoalfather.pontuacao;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.pontuacao.Substituicoes.Escalado;
import com.fantasygoalfather.pontuacao.Substituicoes.Resultado;
import com.fantasygoalfather.pontuacao.Substituicoes.Troca;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubstituicoesTests {

    private static Escalado jogou(long id, String posicao, String pontos) {
        return new Escalado(id, posicao, new BigDecimal(pontos), false, true);
    }

    private static Escalado fora(long id, String posicao, String pontos) {
        return new Escalado(id, posicao, new BigDecimal(pontos), true, false);
    }

    private static Escalado reserva(long id, String posicao, String pontos, boolean entrou) {
        return new Escalado(id, posicao, new BigDecimal(pontos), false, entrou);
    }

    @Test
    void reservaQueJogouEntraNoLugarDoTitularQueNaoEntrou() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ATA", "0"), jogou(2, "MEI", "4")),
                List.of(reserva(10, "ATA", "6.5", true)), 2L);

        assertThat(r.pontuam()).containsOnlyKeys(10L, 2L);
        assertThat(r.pontuam().get(10L)).isEqualByComparingTo("6.5");
        assertThat(r.trocas()).containsExactly(new Troca(1, 10));
        assertThat(r.capitao()).isEqualTo(2L);
    }

    @Test
    void titularQueJogouNaoSaiMesmoComPontuacaoNegativa() {
        Resultado r = Substituicoes.aplicar(List.of(jogou(1, "ATA", "-3")), List.of(reserva(10, "ATA", "8", true)),
                null);

        assertThat(r.pontuam()).containsOnlyKeys(1L);
        assertThat(r.trocas()).isEmpty();
    }

    @Test
    void reservaQueNaoJogouNaoMudaNada() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ATA", "0")), List.of(reserva(10, "ATA", "0", false)),
                null);

        assertThat(r.pontuam()).containsOnlyKeys(1L);
        assertThat(r.trocas()).isEmpty();
    }

    @Test
    void reservaComZeroOuNegativoNaoEntraComoNoCartola() {
        Resultado zero = Substituicoes.aplicar(List.of(fora(1, "GOL", "0")), List.of(reserva(10, "GOL", "0", true)),
                null);
        Resultado negativo = Substituicoes.aplicar(List.of(fora(1, "GOL", "0")),
                List.of(reserva(10, "GOL", "-1.7", true)), null);

        assertThat(zero.trocas()).isEmpty();
        assertThat(negativo.trocas()).isEmpty();
        assertThat(negativo.pontuam()).containsOnlyKeys(1L);
    }

    @Test
    void titularComCartaoNoBancoSaiSeOReservaFezMais() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ZAG", "-1")), List.of(reserva(10, "ZAG", "0.5", true)),
                null);

        assertThat(r.trocas()).containsExactly(new Troca(1, 10));
    }

    @Test
    void comDoisTitularesForaOReservaEntraNoLugarDoPior() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "LAT", "0"), fora(2, "LAT", "-1"), jogou(3, "LAT", "2")),
                List.of(reserva(10, "LAT", "3", true)), null);

        assertThat(r.trocas()).containsExactly(new Troca(2, 10));
        assertThat(r.pontuam()).containsOnlyKeys(1L, 3L, 10L);
    }

    @Test
    void reservaQueSubstituiOCapitaoHerdaABracadeira() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ATA", "0"), jogou(2, "MEI", "4")),
                List.of(reserva(10, "ATA", "9", true)), 1L);

        assertThat(r.trocas()).containsExactly(new Troca(1, 10));
        assertThat(r.capitao()).isEqualTo(10L);
    }

    @Test
    void reservaSoSubstituiAMesmaPosicao() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ATA", "0")), List.of(reserva(10, "MEI", "9", true)),
                null);

        assertThat(r.trocas()).isEmpty();
    }

    // Reserva de luxo (#33)

    @Test
    void luxoEntraNoLugarDoPiorTitularDaPosicaoQueJogou() {
        Resultado r = Substituicoes.aplicar(List.of(jogou(1, "ATA", "2"), jogou(2, "ATA", "-1"), jogou(3, "MEI", "0")),
                List.of(reserva(10, "ATA", "5", true)), 1L, 10L);

        assertThat(r.trocas()).containsExactly(new Troca(2, 10, true));
        assertThat(r.pontuam()).containsOnlyKeys(1L, 3L, 10L);
        assertThat(r.capitao()).isEqualTo(1L);
    }

    @Test
    void luxoComPontuacaoIgualOuMenorNaoEntra() {
        Resultado empate = Substituicoes.aplicar(List.of(jogou(1, "ATA", "2")), List.of(reserva(10, "ATA", "2", true)),
                null, 10L);
        Resultado menor = Substituicoes.aplicar(List.of(jogou(1, "ATA", "2")), List.of(reserva(10, "ATA", "1", true)),
                null, 10L);

        assertThat(empate.trocas()).isEmpty();
        assertThat(menor.trocas()).isEmpty();
    }

    @Test
    void luxoQueNaoEntrouEmCampoNaoEntraNemContraTitularNegativo() {
        Resultado r = Substituicoes.aplicar(List.of(jogou(1, "ATA", "-0.3")), List.of(reserva(10, "ATA", "0", false)),
                null, 10L);

        assertThat(r.trocas()).isEmpty();
    }

    @Test
    void comTitularForaOLuxoFazATrocaComumUmaVezSo() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ATA", "0"), jogou(2, "ATA", "-2")),
                List.of(reserva(10, "ATA", "4", true)), null, 10L);

        assertThat(r.trocas()).containsExactly(new Troca(1, 10, false));
        assertThat(r.pontuam()).containsOnlyKeys(2L, 10L);
    }

    @Test
    void luxoNaoEntraSeUmTitularDaPosicaoFicouForaSemSubstituto() {
        Resultado r = Substituicoes.aplicar(List.of(fora(1, "ATA", "0"), jogou(2, "ATA", "-2")),
                List.of(reserva(10, "ATA", "-1", true)), null, 10L);

        assertThat(r.trocas()).isEmpty();
    }

    @Test
    void luxoQueSubstituiOCapitaoHerdaABracadeira() {
        Resultado r = Substituicoes.aplicar(List.of(jogou(1, "ATA", "1"), jogou(2, "ATA", "6")),
                List.of(reserva(10, "ATA", "8", true)), 1L, 10L);

        assertThat(r.trocas()).containsExactly(new Troca(1, 10, true));
        assertThat(r.capitao()).isEqualTo(10L);
    }

    @Test
    void reservaComumNaoFazATrocaDeLuxo() {
        Resultado r = Substituicoes.aplicar(List.of(jogou(1, "ATA", "1")), List.of(reserva(10, "ATA", "8", true)),
                null, null);

        assertThat(r.trocas()).isEmpty();
    }
}
