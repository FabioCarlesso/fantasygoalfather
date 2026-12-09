package com.fantasygoalfather.conta;

/** Papel do usuário na liga. */
public enum Papel {
    USER,
    ADMIN;

    /** Authority usada pelo Spring Security ({@code hasRole("ADMIN")}). */
    public String authority() {
        return "ROLE_" + name();
    }
}
