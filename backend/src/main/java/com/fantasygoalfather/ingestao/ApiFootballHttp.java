package com.fantasygoalfather.ingestao;

import java.util.Map;

/**
 * Transporte HTTP da API-Football: uma chamada GET, sem cache nem controle de cota (isso fica no
 * {@link ApiFootballCliente}). Separado para os testes trocarem por respostas fixas, sem rede.
 */
public interface ApiFootballHttp {

    /**
     * Faz {@code GET /<endpoint>?<parametros>}.
     *
     * @return status, corpo e o restante da cota diária informado pela API (nulo se ausente)
     */
    Resposta get(String endpoint, Map<String, String> parametros);

    /** Resposta crua da API. */
    record Resposta(int status, String corpo, Integer restantesHoje) {
    }
}
