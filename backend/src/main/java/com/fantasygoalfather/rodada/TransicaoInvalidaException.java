package com.fantasygoalfather.rodada;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Transição de estado não permitida, ou pedida para uma rodada que não é a atual: 409 na API. */
public class TransicaoInvalidaException extends ResponseStatusException {

    public TransicaoInvalidaException(String mensagem) {
        super(HttpStatus.CONFLICT, mensagem);
    }
}
