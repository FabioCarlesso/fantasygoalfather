package com.fantasygoalfather.catalogo;

/** Quem definiu o status atual do atleta. A edição do ADMIN ({@link #MANUAL}) prevalece sobre o automático. */
public enum OrigemStatus {
    /** Vindo da API-Football ({@code /injuries}) ou o padrão "provável". */
    AUTOMATICO,
    /** Definido pelo ADMIN: o automático não o altera até a abertura da próxima rodada, ou até o ADMIN devolver. */
    MANUAL
}
