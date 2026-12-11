package com.fantasygoalfather.liga;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

/**
 * Ranking de uma liga de pontos corridos. Puro (sem banco): recebe o resultado de cada participante por rodada e
 * devolve as posições no geral e na rodada, com a variação em relação à rodada anterior.
 * <p>
 * Ordem: pontos, os critérios de desempate da liga e, se tudo empatar, o nome do time (ou do participante, sem
 * time) e o ID, para a ordem ser sempre a mesma. Rodada sem resultado vale 0 ponto.
 */
public final class CalculadoraRanking {

    private CalculadoraRanking() {
    }

    /** Resultado do time numa rodada: pontos e patrimônio depois dela. */
    public record Resultado(BigDecimal pontos, BigDecimal patrimonio) {
    }

    /**
     * Membro da liga.
     *
     * @param timeId nulo se ele ainda não criou o time
     * @param patrimonioInicial patrimônio antes da 1ª rodada (nulo sem time)
     * @param resultados por número da rodada
     */
    public record Participante(long usuarioId, String nome, Long timeId, String time, BigDecimal patrimonioInicial,
            NavigableMap<Integer, Resultado> resultados) {

        String rotulo() {
            return time == null ? nome : time;
        }

        BigDecimal pontosNa(Integer rodada) {
            Resultado r = rodada == null ? null : resultados.get(rodada);
            return r == null ? BigDecimal.ZERO : r.pontos();
        }

        BigDecimal pontosAte(Integer rodada) {
            return ate(rodada).stream().map(Resultado::pontos).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal maiorPontuacaoAte(Integer rodada) {
            return ate(rodada).stream().map(Resultado::pontos).max(Comparator.naturalOrder())
                    .orElse(BigDecimal.ZERO);
        }

        BigDecimal patrimonioEm(Integer rodada) {
            var ultimo = rodada == null ? null : resultados.floorEntry(rodada);
            return ultimo == null ? patrimonioInicial : ultimo.getValue().patrimonio();
        }

        private Collection<Resultado> ate(Integer rodada) {
            return rodada == null ? List.of() : resultados.headMap(rodada, true).values();
        }
    }

    /** Linha do ranking. Variação positiva: subiu; nula: não há rodada anterior para comparar. */
    public record Linha(Participante participante, int posicaoGeral, Integer variacaoGeral, BigDecimal pontosGeral,
            int posicaoRodada, Integer variacaoRodada, BigDecimal pontosRodada, BigDecimal maiorPontuacao,
            BigDecimal patrimonio) {
    }

    /**
     * Ranking depois da rodada, na ordem do geral.
     *
     * @param rodada rodada de referência; nula se nenhuma foi consolidada (todos com 0)
     * @param anterior rodada com que comparar as posições; nula: sem variação
     */
    public static List<Linha> calcular(List<Participante> participantes, Integer rodada, Integer anterior,
            List<CriterioDesempate> desempate) {
        Map<Long, Integer> geral = posicoes(participantes, rodada, true, desempate);
        Map<Long, Integer> naRodada = posicoes(participantes, rodada, false, desempate);
        Map<Long, Integer> geralAntes = posicoes(participantes, anterior, true, desempate);
        Map<Long, Integer> naAnterior = posicoes(participantes, anterior, false, desempate);
        return participantes.stream().map(p -> {
            long id = p.usuarioId();
            return new Linha(p, geral.get(id), anterior == null ? null : geralAntes.get(id) - geral.get(id),
                    p.pontosAte(rodada), naRodada.get(id),
                    anterior == null ? null : naAnterior.get(id) - naRodada.get(id), p.pontosNa(rodada),
                    p.maiorPontuacaoAte(rodada), p.patrimonioEm(rodada));
        }).sorted(Comparator.comparingInt(Linha::posicaoGeral)).toList();
    }

    private static Map<Long, Integer> posicoes(List<Participante> participantes, Integer rodada, boolean geral,
            List<CriterioDesempate> desempate) {
        Comparator<Participante> ordem = Comparator.comparing(
                (Participante p) -> geral ? p.pontosAte(rodada) : p.pontosNa(rodada), Comparator.reverseOrder());
        for (CriterioDesempate criterio : desempate) {
            ordem = ordem.thenComparing((Participante p) -> switch (criterio) {
                case MAIOR_PONTUACAO -> p.maiorPontuacaoAte(rodada);
                case PATRIMONIO -> p.patrimonioEm(rodada);
            }, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        List<Participante> ordenados = participantes.stream()
                .sorted(ordem.thenComparing(Participante::rotulo, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Participante::usuarioId))
                .toList();
        Map<Long, Integer> posicoes = new HashMap<>();
        for (Participante p : ordenados) {
            posicoes.put(p.usuarioId(), posicoes.size() + 1);
        }
        return posicoes;
    }
}
