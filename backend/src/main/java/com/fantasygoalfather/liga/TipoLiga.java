package com.fantasygoalfather.liga;

/** Formato da disputa (constraint {@code ck_liga_tipo}). */
public enum TipoLiga {
    /** Soma dos pontos de todas as rodadas consolidadas da temporada. */
    PONTOS_CORRIDOS,
    /** Eliminatória (#29): uma rodada por fase, quem fizer mais pontos passa. */
    MATA_MATA
}
