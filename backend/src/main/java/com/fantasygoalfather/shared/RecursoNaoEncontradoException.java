package com.fantasygoalfather.shared;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Recurso inexistente: vira 404 no formato Problem Details. */
public class RecursoNaoEncontradoException extends ResponseStatusException {

    public RecursoNaoEncontradoException(String mensagem) {
        super(HttpStatus.NOT_FOUND, mensagem);
    }
}
