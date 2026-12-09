package com.fantasygoalfather.conta;

/** Login de um e-mail que não está na lista de convites. */
public class NaoConvidadoException extends RuntimeException {

    public NaoConvidadoException(String email) {
        super("E-mail não convidado: " + email);
    }
}
