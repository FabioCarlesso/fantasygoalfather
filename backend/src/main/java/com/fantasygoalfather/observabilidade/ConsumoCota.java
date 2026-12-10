package com.fantasygoalfather.observabilidade;

/**
 * Consumo diário da cota da API-Football, para o painel e o alerta de 80%.
 * <p>
 * Implementado pela guarda de cota da ingestão. É opcional: sem implementação, o app sobe e a verificação
 * da cota não faz nada.
 */
public interface ConsumoCota {

    /** Requisições já feitas hoje (o dia da cota da API-Football vira à meia-noite UTC). */
    int consumoHoje();

    /** Limite diário do plano (100 no Free). Zero ou negativo desliga o alerta. */
    int limiteDiario();
}
