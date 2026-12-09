package com.fantasygoalfather.conta;

/** Usuário logado, como o front enxerga. */
public record UsuarioDto(Long id, String nome, String email, String foto, Papel papel) {

    static UsuarioDto de(Usuario u) {
        return new UsuarioDto(u.getId(), u.getNome(), u.getEmail(), u.getFoto(), u.getPapel());
    }
}
