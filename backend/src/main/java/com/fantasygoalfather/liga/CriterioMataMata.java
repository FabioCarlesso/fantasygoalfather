package com.fantasygoalfather.liga;

/**
 * Desempate de um confronto do mata-mata (#29), aplicado na ordem configurada na liga. Se tudo empatar, passa o
 * melhor cabeça de chave (a menor semente), para nunca ficar sem vencedor.
 */
public enum CriterioMataMata {
    /** Mais pontos na temporada até a rodada do confronto. */
    PONTOS_TEMPORADA,
    /** Maior pontuação em uma rodada da temporada até a do confronto. */
    MAIOR_PONTUACAO,
    /** Maior patrimônio depois da rodada do confronto. */
    PATRIMONIO
}
