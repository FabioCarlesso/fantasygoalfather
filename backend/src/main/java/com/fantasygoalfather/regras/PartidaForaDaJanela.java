package com.fantasygoalfather.regras;

/** O que fazer com partida adiada ou antecipada para fora da janela da rodada. */
public enum PartidaForaDaJanela {
    /** Atletas e técnicos dos dois clubes pontuam 0 na rodada (comportamento do Cartola 2026). */
    INVALIDA,
    /** A partida conta normalmente para a rodada. */
    VALIDA
}
