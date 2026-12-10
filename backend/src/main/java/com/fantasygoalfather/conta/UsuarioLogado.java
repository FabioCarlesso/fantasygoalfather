package com.fantasygoalfather.conta;

import java.io.Serializable;

/**
 * Principal da requisição, o mesmo para login com Google e com usuário e senha. É montado a cada
 * requisição a partir do banco (ver {@link SessaoUsuarioFilter}), então reflete na hora um papel
 * alterado ou uma conta desativada. Use com {@code @AuthenticationPrincipal UsuarioLogado eu}.
 */
public record UsuarioLogado(Long id, Papel papel) implements Serializable {}
