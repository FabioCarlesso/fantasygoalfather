package com.fantasygoalfather.catalogo;

/**
 * Status do atleta para a rodada. Contundido e suspenso vêm da API-Football; provável e dúvida são
 * definidos pelo ADMIN. Indisponíveis podem ser escalados e pontuam 0 se não jogarem (docs/REGRAS.md).
 */
public enum StatusAtleta {
    PROVAVEL,
    DUVIDA,
    SUSPENSO,
    CONTUNDIDO,
    NULO
}
