package com.fantasygoalfather.conta;

/** Usuário logado, como o front enxerga. */
public record UsuarioDto(Long id, String nome, String login, String email, String foto, Papel papel, boolean temSenha) {

    static UsuarioDto de(Usuario u) {
        return new UsuarioDto(u.getId(), u.getNome(), u.getLogin(), u.getEmail(), u.getFoto(), u.getPapel(), u.temSenha());
    }
}
