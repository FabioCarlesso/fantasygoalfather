package com.fantasygoalfather.liga;

import static com.fantasygoalfather.liga.CriterioDesempate.MAIOR_PONTUACAO;
import static com.fantasygoalfather.liga.CriterioDesempate.PATRIMONIO;
import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.liga.CalculadoraRanking.Linha;
import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.CalculadoraRanking.Resultado;
import java.math.BigDecimal;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class CalculadoraRankingTests {

    private static final BigDecimal INICIAL = new BigDecimal("100");
    private static final List<CriterioDesempate> PADRAO = new ConfigLiga(null).desempate();

    @Test
    void somaAsRodadasEMostraQuemSubiuEQuemDesceu() {
        // Geral: depois da 1ª, Ana 60, Beto 50, Caio 40; depois da 2ª, Caio 130, Ana 100, Beto 80.
        List<Participante> todos = List.of(
                time(1, "Ana", "60/100", "40/100"), time(2, "Beto", "50/100", "30/100"),
                time(3, "Caio", "40/100", "90/100"));

        List<Linha> linhas = CalculadoraRanking.calcular(todos, 2, 1, PADRAO);

        assertThat(linhas).extracting(l -> l.participante().time()).containsExactly("Caio", "Ana", "Beto");
        assertThat(linhas).extracting(Linha::posicaoGeral).containsExactly(1, 2, 3);
        assertThat(linhas).extracting(Linha::variacaoGeral).containsExactly(2, -1, -1);
        assertThat(linhas).extracting(l -> l.pontosGeral().toPlainString()).containsExactly("130", "100", "80");
        assertThat(linhas).extracting(Linha::posicaoRodada).containsExactly(1, 2, 3);
        // Na 1ª rodada não há com o que comparar.
        assertThat(CalculadoraRanking.calcular(todos, 1, null, PADRAO)).extracting(Linha::variacaoGeral)
                .containsOnlyNulls();
    }

    @Test
    void desempataNaOrdemConfiguradaNaLiga() {
        // Todos com 100 pontos: a Ana tem a maior rodada (70); o Beto, o maior patrimônio.
        List<Participante> todos = List.of(
                time(1, "Beto", "50/100", "50/130"), time(2, "Caio", "40/100", "60/110"),
                time(3, "Ana", "70/100", "30/90"));

        assertThat(nomes(todos, List.of(MAIOR_PONTUACAO, PATRIMONIO))).containsExactly("Ana", "Caio", "Beto");
        assertThat(nomes(todos, List.of(PATRIMONIO, MAIOR_PONTUACAO))).containsExactly("Beto", "Caio", "Ana");
        // Sem critério (ou tudo empatado): nome, sempre na mesma ordem.
        assertThat(nomes(todos, List.of())).containsExactly("Ana", "Beto", "Caio");
    }

    @Test
    void empateTotalTemOrdemEstavelPeloNomeEPeloId() {
        List<Participante> todos = List.of(time(9, "zebra", "10/100"), time(4, "Azul", "10/100"),
                time(2, "azul", "10/100"));
        assertThat(CalculadoraRanking.calcular(todos, 1, null, PADRAO)).extracting(l -> l.participante().usuarioId())
                .containsExactly(2L, 4L, 9L);
    }

    @Test
    void semTimeOuSemRodadaConsolidadaValeZero() {
        Participante semTime = new Participante(1, "Zeca", null, null, null, new TreeMap<>());
        Participante negativo = time(2, "Negativo", "-3/95");

        List<Linha> linhas = CalculadoraRanking.calcular(List.of(negativo, semTime), 1, null, PADRAO);
        assertThat(linhas.getFirst().participante()).isEqualTo(semTime);
        assertThat(linhas.getFirst().pontosGeral()).isEqualByComparingTo("0");
        assertThat(linhas.getFirst().patrimonio()).isNull();
        assertThat(linhas.getLast().maiorPontuacao()).isEqualByComparingTo("-3");

        List<Linha> semRodada = CalculadoraRanking.calcular(List.of(negativo, semTime), null, null, PADRAO);
        assertThat(semRodada).allSatisfy(l -> assertThat(l.pontosGeral()).isEqualByComparingTo("0"));
        // Quem tem time tem as cartoletas iniciais e fica na frente no desempate por patrimônio.
        assertThat(semRodada.getFirst().patrimonio()).isEqualByComparingTo(INICIAL);
        assertThat(CalculadoraRanking.calcular(List.of(), null, null, PADRAO)).isEmpty();
    }

    private static List<String> nomes(List<Participante> todos, List<CriterioDesempate> desempate) {
        return CalculadoraRanking.calcular(todos, 2, 1, desempate).stream().map(l -> l.participante().time()).toList();
    }

    /** Resultados por rodada, no formato {@code pontos/patrimônio}. */
    private static Participante time(long id, String nome, String... rodadas) {
        TreeMap<Integer, Resultado> resultados = new TreeMap<>();
        for (int i = 0; i < rodadas.length; i++) {
            String[] partes = rodadas[i].split("/");
            resultados.put(i + 1, new Resultado(new BigDecimal(partes[0]), new BigDecimal(partes[1])));
        }
        return new Participante(id, nome, id, nome, INICIAL, resultados);
    }
}
