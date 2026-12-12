package com.fantasygoalfather.liga;

/** Situação de um período de premiação, pelas rodadas consolidadas. */
public enum StatusPeriodo {
    /** Nenhuma rodada do período foi consolidada. */
    FUTURO,
    /** Parte das rodadas foi consolidada: o pódio é parcial. */
    EM_ANDAMENTO,
    /** Todas as rodadas foram consolidadas: o pódio é o dos vencedores. */
    ENCERRADO
}
