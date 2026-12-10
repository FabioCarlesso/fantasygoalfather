package com.fantasygoalfather.ingestao;

/** A API-Football respondeu com erro (HTTP fora de 2xx ou {@code errors} preenchido) ou não pôde ser chamada. */
public class ApiFootballException extends RuntimeException {

    public ApiFootballException(String mensagem) {
        super(mensagem);
    }

    public ApiFootballException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
