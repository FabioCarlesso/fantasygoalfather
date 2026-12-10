package com.fantasygoalfather.ingestao;

/**
 * A cota da API acabou (diária, descontada a reserva, ou o limite por minuto persistiu após as
 * tentativas). Não é falha: o job adia o restante para a próxima execução.
 */
public class CotaEsgotadaException extends RuntimeException {

    public CotaEsgotadaException(String mensagem) {
        super(mensagem);
    }
}
