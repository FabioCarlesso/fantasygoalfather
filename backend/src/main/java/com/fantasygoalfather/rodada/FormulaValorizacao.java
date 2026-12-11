package com.fantasygoalfather.rodada;

import com.fantasygoalfather.regras.ParametrosValorizacao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Fórmula da valorização (docs/REGRAS.md §5):
 * <pre>
 * variação   = k × (pontos − referência), limitada a ±máxima
 * referência = limiar × preço                                          (rodadas iniciais)
 *            = peso × média móvel + (1 − peso) × limiar × preço        (depois)
 * </pre>
 * A média móvel é a dos pontos do atleta nos últimos {@code janelaMedia} jogos da temporada antes da rodada. Cada
 * jogo que falta (atleta novo ou que jogou pouco) entra como {@code limiar × preço}.
 */
final class FormulaValorizacao {

    /** Casas das contas intermediárias; o preço tem 2. */
    private static final int ESCALA = 10;

    private FormulaValorizacao() {
    }

    /**
     * Preço do atleta na rodada seguinte, com 2 casas.
     *
     * @param rodada número da rodada consolidada
     * @param preco preço do atleta nessa rodada
     * @param pontos pontos que ele fez nela
     * @param ultimosJogos pontos dele nos jogos anteriores da temporada, no máximo {@code janelaMedia}
     */
    static BigDecimal novoPreco(ParametrosValorizacao p, int rodada, BigDecimal preco, BigDecimal pontos,
            List<BigDecimal> ultimosJogos) {
        BigDecimal variacao = p.k().multiply(pontos.subtract(referencia(p, rodada, preco, ultimosJogos)))
                .min(p.variacaoMaxima()).max(p.variacaoMaxima().negate())
                .setScale(2, RoundingMode.HALF_UP);
        // O piso segura a queda, mas não sobe o preço de quem já está abaixo dele.
        return preco.add(variacao).max(preco.min(p.precoMinimo())).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal referencia(ParametrosValorizacao p, int rodada, BigDecimal preco,
            List<BigDecimal> ultimosJogos) {
        BigDecimal porPreco = p.limiar().multiply(preco);
        if (rodada <= p.rodadasIniciais()) {
            return porPreco;
        }
        BigDecimal soma = porPreco.multiply(BigDecimal.valueOf(p.janelaMedia() - ultimosJogos.size()));
        for (BigDecimal jogo : ultimosJogos) {
            soma = soma.add(jogo);
        }
        BigDecimal media = soma.divide(BigDecimal.valueOf(p.janelaMedia()), ESCALA, RoundingMode.HALF_UP);
        return p.pesoMedia().multiply(media).add(BigDecimal.ONE.subtract(p.pesoMedia()).multiply(porPreco));
    }
}
