package com.fantasygoalfather.liga;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.liga.CalculadoraPeriodos.Periodo;
import com.fantasygoalfather.liga.CalculadoraRanking.Linha;
import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.CalculadoraRanking.Resultado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class CalculadoraPeriodosTests {

    private static final BigDecimal INICIAL = new BigDecimal("100");

    @Test
    void turnosDividemAs38Rodadas() {
        List<Periodo> turnos = CalculadoraPeriodos.turnos();
        assertThat(turnos).extracting(Periodo::codigo).containsExactly("TURNO-1", "TURNO-2");
        assertThat(turnos).extracting(Periodo::nome).containsExactly("1º turno", "2º turno");
        assertThat(turnos.get(0).primeira()).isEqualTo(1);
        assertThat(turnos.get(0).ultima()).isEqualTo(19);
        assertThat(turnos.get(1).primeira()).isEqualTo(20);
        assertThat(turnos.get(1).ultima()).isEqualTo(38);
    }

    @Test
    void rodadaQueCruzaOMesEntraNoMesDoPrimeiroJogo() {
        List<Periodo> meses = CalculadoraPeriodos.meses(Map.of(
                1, OffsetDateTime.parse("2026-04-25T19:00:00-03:00"),
                // Começa em 30/04 e termina em maio: é de abril.
                2, OffsetDateTime.parse("2026-04-30T21:30:00-03:00"),
                3, OffsetDateTime.parse("2026-05-09T16:00:00-03:00"),
                // 01/06 às 00:30 em UTC ainda é 31/05 em Brasília.
                4, OffsetDateTime.parse("2026-06-01T00:30:00Z"),
                5, OffsetDateTime.parse("2026-06-06T18:30:00-03:00")));

        assertThat(meses).extracting(Periodo::codigo).containsExactly("MES-2026-04", "MES-2026-05", "MES-2026-06");
        assertThat(meses).extracting(Periodo::nome).containsExactly("Abril", "Maio", "Junho");
        assertThat(meses).extracting(Periodo::rodadas).containsExactly(List.of(1, 2), List.of(3, 4), List.of(5));
        assertThat(CalculadoraPeriodos.meses(Map.of())).isEmpty();
    }

    @Test
    void situacaoPelasRodadasConsolidadas() {
        Periodo maio = new Periodo(TipoPeriodo.MES, "MES-2026-05", "Maio", List.of(3, 4, 5));
        assertThat(maio.status(List.of(1, 2))).isEqualTo(StatusPeriodo.FUTURO);
        assertThat(maio.status(List.of(1, 2, 3, 4))).isEqualTo(StatusPeriodo.EM_ANDAMENTO);
        assertThat(maio.encerradas(List.of(1, 2, 3, 4))).containsExactly(3, 4);
        assertThat(maio.status(List.of(1, 2, 3, 4, 5, 6))).isEqualTo(StatusPeriodo.ENCERRADO);
        assertThat(CalculadoraPeriodos.porCodigo(List.of(maio), "mes-2026-05")).contains(maio);
        assertThat(CalculadoraPeriodos.porCodigo(List.of(maio), "MES-2026-06")).isEmpty();
    }

    @Test
    void rankingDoPeriodoSoContaAsRodadasDele() {
        // Na temporada a Ana lidera (100 x 70), mas no mês das rodadas 2 e 3 dá Beto (60 x 20).
        Periodo mes = new Periodo(TipoPeriodo.MES, "MES-2026-05", "Maio", List.of(2, 3));
        List<Participante> todos = List.of(
                time(1, "Ana", "80/120", "10/110", "10/115"),
                time(2, "Beto", "10/90", "30/95", "30/130"));

        List<Participante> recortados = CalculadoraPeriodos.recortar(todos, mes);
        List<Linha> linhas = CalculadoraRanking.calcular(recortados, 3, 2, List.of(CriterioDesempate.PATRIMONIO));

        assertThat(linhas).extracting(l -> l.participante().time()).containsExactly("Beto", "Ana");
        assertThat(linhas).extracting(l -> l.pontosGeral().toPlainString()).containsExactly("60", "20");
        assertThat(linhas).extracting(l -> l.maiorPontuacao().toPlainString()).containsExactly("30", "10");
        // O patrimônio de partida do período é o de depois da rodada 1.
        assertThat(recortados.get(0).patrimonioInicial()).isEqualByComparingTo("120");
        assertThat(recortados.get(0).resultados()).containsOnlyKeys(2, 3);
    }

    @Test
    void empateNoPeriodoUsaODesempateDentroDele() {
        // Ambos com 40 no turno; a maior rodada do turno é da Ana (30), mesmo o Beto tendo feito 90 antes.
        Periodo periodo = new Periodo(TipoPeriodo.TURNO, "TURNO-2", "2º turno", List.of(2, 3));
        List<Participante> todos = List.of(
                time(1, "Beto", "90/100", "20/100", "20/100"),
                time(2, "Ana", "0/100", "30/100", "10/100"));
        List<Linha> linhas = CalculadoraRanking.calcular(CalculadoraPeriodos.recortar(todos, periodo), 3, null,
                List.of(CriterioDesempate.MAIOR_PONTUACAO));
        assertThat(linhas).extracting(l -> l.participante().time()).containsExactly("Ana", "Beto");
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
