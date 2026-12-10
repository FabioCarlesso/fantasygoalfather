package com.fantasygoalfather.ingestao.cartola;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Arquivo do Cartola ausente ou em formato inesperado: vira 400 com o motivo. */
class ArquivoCartolaInvalidoException extends ResponseStatusException {

    ArquivoCartolaInvalidoException(String motivo) {
        super(HttpStatus.BAD_REQUEST, motivo);
    }
}
