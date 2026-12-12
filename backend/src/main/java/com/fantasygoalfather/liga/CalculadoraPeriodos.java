package com.fantasygoalfather.liga;

import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.CalculadoraRanking.Resultado;
import java.time.Month;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Períodos de premiação (#28) e o recorte do ranking a eles. Puro (sem banco).
 * <p>
 * Turnos: 1º turno, rodadas 1 a 19; 2º turno, 20 a 38 (docs/REGRAS.md §6). Meses: a rodada entra no mês do seu 1º
 * jogo, no horário de Brasília, mesmo que os outros jogos caiam no mês seguinte. Rodada ainda sem jogo marcado não
 * entra em mês nenhum.
 */
public final class CalculadoraPeriodos {

    /** Rodadas de uma temporada do Brasileirão. */
    public static final int RODADAS_TEMPORADA = 38;

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final int RODADAS_TURNO = RODADAS_TEMPORADA / 2;

    private CalculadoraPeriodos() {
    }

    /**
     * Período de premiação.
     *
     * @param codigo identificador estável, usado na API: {@code TURNO-1}, {@code MES-2026-05}
     * @param rodadas números das rodadas, em ordem
     */
    public record Periodo(TipoPeriodo tipo, String codigo, String nome, List<Integer> rodadas) {

        public int primeira() {
            return rodadas.getFirst();
        }

        public int ultima() {
            return rodadas.getLast();
        }

        /** Situação conforme as rodadas consolidadas da temporada. */
        public StatusPeriodo status(Collection<Integer> consolidadas) {
            long encerradas = encerradas(consolidadas).size();
            return encerradas == 0 ? StatusPeriodo.FUTURO
                    : encerradas == rodadas.size() ? StatusPeriodo.ENCERRADO : StatusPeriodo.EM_ANDAMENTO;
        }

        /** Rodadas do período já consolidadas, em ordem. */
        public List<Integer> encerradas(Collection<Integer> consolidadas) {
            return rodadas.stream().filter(consolidadas::contains).toList();
        }
    }

    /** Os dois turnos. */
    public static List<Periodo> turnos() {
        return List.of(turno(1, 1, RODADAS_TURNO), turno(2, RODADAS_TURNO + 1, RODADAS_TEMPORADA));
    }

    /**
     * Meses da temporada, em ordem.
     *
     * @param primeiroJogo data do 1º jogo de cada rodada; rodadas sem jogo ficam de fora
     */
    public static List<Periodo> meses(Map<Integer, OffsetDateTime> primeiroJogo) {
        TreeMap<YearMonth, List<Integer>> porMes = new TreeMap<>();
        new TreeMap<>(primeiroJogo).forEach((rodada, data) -> porMes
                .computeIfAbsent(YearMonth.from(data.atZoneSameInstant(FUSO_BRASIL)), m -> new ArrayList<>())
                .add(rodada));
        return porMes.entrySet().stream()
                .map(e -> new Periodo(TipoPeriodo.MES, "MES-" + e.getKey(), nomeDoMes(e.getKey().getMonth()),
                        List.copyOf(e.getValue())))
                .toList();
    }

    /** Procura o período pelo código entre os dados. */
    public static Optional<Periodo> porCodigo(List<Periodo> periodos, String codigo) {
        return periodos.stream().filter(p -> p.codigo().equalsIgnoreCase(codigo)).findFirst();
    }

    /**
     * Participantes só com os resultados das rodadas do período, para o ranking dele sair de
     * {@link CalculadoraRanking#calcular}: os pontos somam só o período, a maior pontuação é a do período e o
     * patrimônio de partida é o de antes da 1ª rodada dele.
     */
    public static List<Participante> recortar(List<Participante> participantes, Periodo periodo) {
        return participantes.stream().map(p -> {
            NavigableMap<Integer, Resultado> doPeriodo = new TreeMap<>(
                    p.resultados().subMap(periodo.primeira(), true, periodo.ultima(), true));
            doPeriodo.keySet().retainAll(periodo.rodadas());
            return new Participante(p.usuarioId(), p.nome(), p.timeId(), p.time(),
                    p.patrimonioEm(periodo.primeira() - 1), doPeriodo);
        }).toList();
    }

    private static Periodo turno(int numero, int primeira, int ultima) {
        return new Periodo(TipoPeriodo.TURNO, "TURNO-" + numero, numero + "º turno",
                IntStream.rangeClosed(primeira, ultima).boxed().toList());
    }

    private static String nomeDoMes(Month mes) {
        String nome = mes.getDisplayName(TextStyle.FULL_STANDALONE, PT_BR);
        return nome.substring(0, 1).toUpperCase(PT_BR) + nome.substring(1);
    }
}
