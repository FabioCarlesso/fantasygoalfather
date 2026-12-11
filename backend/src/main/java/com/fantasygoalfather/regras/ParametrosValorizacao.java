package com.fantasygoalfather.regras;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/**
 * Parâmetros da valorização de preços de uma temporada (docs/REGRAS.md §5), em {@code config_jogo}.
 *
 * @param k cartoletas por ponto acima (ou abaixo) da referência
 * @param limiar pontos por cartoleta do preço que deixam o preço parado
 * @param rodadasIniciais até esta rodada (inclusive) a referência é só {@code limiar × preço}
 * @param janelaMedia jogos do atleta na média móvel
 * @param pesoMedia peso da média móvel na referência, de 0 a 1 (o resto é {@code limiar × preço})
 * @param variacaoMaxima limite da variação, para cima e para baixo
 * @param precoMinimo piso do preço
 */
@Embeddable
public record ParametrosValorizacao(
        @Column(name = "valorizacao_k", nullable = false, precision = 6, scale = 4) BigDecimal k,
        @Column(name = "valorizacao_limiar", nullable = false, precision = 6, scale = 4) BigDecimal limiar,
        @Column(name = "valorizacao_rodadas_iniciais", nullable = false) Integer rodadasIniciais,
        @Column(name = "valorizacao_janela_media", nullable = false) Integer janelaMedia,
        @Column(name = "valorizacao_peso_media", nullable = false, precision = 3, scale = 2) BigDecimal pesoMedia,
        @Column(name = "valorizacao_variacao_maxima", nullable = false, precision = 6, scale = 2)
        BigDecimal variacaoMaxima,
        @Column(name = "valorizacao_preco_minimo", nullable = false, precision = 6, scale = 2)
        BigDecimal precoMinimo) {
}
