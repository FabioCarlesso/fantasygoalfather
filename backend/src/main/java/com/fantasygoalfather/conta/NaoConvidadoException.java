package com.fantasygoalfather.conta;

/** Login com Google de um e-mail sem usuário ativo na liga (nem na lista de admins). */
public class NaoConvidadoException extends RuntimeException {

    private final boolean desativado;

    public NaoConvidadoException(String email, boolean desativado) {
        super((desativado ? "Conta desativada: " : "E-mail não cadastrado: ") + email);
        this.desativado = desativado;
    }

    /** A conta existe, mas foi desativada pelo ADMIN. */
    public boolean isDesativado() {
        return desativado;
    }
}
