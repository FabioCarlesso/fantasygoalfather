package com.fantasygoalfather.liga;

/** Critérios de desempate do ranking (docs/REGRAS.md §6), aplicados na ordem configurada na liga. */
public enum CriterioDesempate {
    /** Maior pontuação em uma rodada da temporada. */
    MAIOR_PONTUACAO,
    /** Maior patrimônio. */
    PATRIMONIO
}
