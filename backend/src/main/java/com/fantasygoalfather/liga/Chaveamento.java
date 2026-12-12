package com.fantasygoalfather.liga;

/** Como o sorteio do mata-mata (#29) monta a chave. */
public enum Chaveamento {
    /** Ordem aleatória: a semente é a ordem do sorteio. */
    ALEATORIO,
    /**
     * Pela classificação na temporada antes da rodada inicial (pontos e o desempate do mata-mata): o 1º enfrenta o
     * último, e os dois melhores só se cruzam na final.
     */
    RANKING
}
