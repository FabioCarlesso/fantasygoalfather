package com.fantasygoalfather.rodada;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.regras.ParametrosValorizacao;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Fórmula da valorização. Os mesmos casos estão em scripts/test_calibrar_valorizacao.py: mantenha os dois iguais. */
class FormulaValorizacaoTests {

    /** k 0,20, limiar 0,50, 3 rodadas iniciais, média de 3 jogos com peso 0,5, ±4,00 e piso de C$ 1,00. */
    private static final ParametrosValorizacao PADRAO = parametros("0.5", "4.00");

    @ParameterizedTest(name = "rodada {0}, preço {1}, {2} pontos, jogos {3}: {4}")
    @CsvSource(value = {
            // Rodadas iniciais: referência = 0,5 × 10 = 5, sem olhar os jogos anteriores.
            "1 | 10.00 | 8.00   |            | 10.60",
            "3 | 10.00 | 8.00   | 9, 9       | 10.60",
            "3 | 10.00 | 5.00   |            | 10.00",
            // Pontos negativos: 0,2 × (−3 − 5) = −1,60.
            "2 | 10.00 | -3.00  |            | 8.40",
            // Média móvel (6 + 9 + 3) ÷ 3 = 6: referência = 0,5 × 6 + 0,5 × 5 = 5,50.
            "4 | 10.00 | 8.00   | 6, 9, 3    | 10.50",
            // Só 1 jogo: (9 + 5 + 5) ÷ 3 = 6,3333; referência 5,6667.
            "4 | 10.00 | 8.00   | 9          | 10.47",
            // Nenhum jogo (atleta novo): igual às rodadas iniciais.
            "20 | 10.00 | 8.00  |            | 10.60",
            // Média móvel negativa: −3; referência = −1,50 + 2,50 = 1, e 0,2 × (0 − 1) = −0,20.
            "10 | 10.00 | 0.00  | -3, -4, -2 | 9.80",
            // Limite de ±4: 0,2 × (40 − 5) = 7 e 0,2 × (−30 − 5) = −7.
            "1 | 10.00 | 40.00  |            | 14.00",
            "1 | 10.00 | -30.00 |            | 6.00",
            // Piso: 1,50 − 1,15 = 0,35.
            "1 | 1.50  | -5.00  |            | 1.00",
            // Já abaixo do piso: não cai nem sobe por causa dele, e sobe pela pontuação.
            "1 | 0.63  | -5.00  |            | 0.63",
            "1 | 0.63  | 1.32   |            | 0.83",
            // Arredondamento da variação (metade para longe do zero): +0,125 → 0,13 e −0,125 → −0,13.
            "1 | 10.00 | 5.625  |            | 10.13",
            "1 | 10.00 | 4.375  |            | 9.87",
    }, delimiter = '|')
    void novoPreco(int rodada, BigDecimal preco, BigDecimal pontos, String jogos, BigDecimal esperado) {
        assertThat(FormulaValorizacao.novoPreco(PADRAO, rodada, preco, pontos, lista(jogos))).isEqualTo(esperado);
    }

    @Test
    void pesoUmUsaSoAMediaMovelEPesoZeroSoOPreco() {
        List<BigDecimal> jogos = lista("6, 9, 3");
        assertThat(FormulaValorizacao.novoPreco(parametros("1", "4.00"), 4, new BigDecimal("10.00"),
                new BigDecimal("8.00"), jogos)).isEqualTo("10.40");
        assertThat(FormulaValorizacao.novoPreco(parametros("0", "4.00"), 4, new BigDecimal("10.00"),
                new BigDecimal("8.00"), jogos)).isEqualTo("10.60");
    }

    @Test
    void variacaoMaximaZeroCongelaOPreco() {
        assertThat(FormulaValorizacao.novoPreco(parametros("0.5", "0"), 1, new BigDecimal("10.00"),
                new BigDecimal("20.00"), List.of())).isEqualTo("10.00");
    }

    private static ParametrosValorizacao parametros(String peso, String maxima) {
        return new ParametrosValorizacao(new BigDecimal("0.20"), new BigDecimal("0.50"), 3, 3, new BigDecimal(peso),
                new BigDecimal(maxima), new BigDecimal("1.00"));
    }

    private static List<BigDecimal> lista(String jogos) {
        return jogos == null ? List.of() : Arrays.stream(jogos.split(",")).map(String::trim).map(BigDecimal::new)
                .toList();
    }
}
