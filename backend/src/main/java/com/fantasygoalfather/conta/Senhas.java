package com.fantasygoalfather.conta;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Política e hash das senhas do login local (BCrypt via {@code DelegatingPasswordEncoder}). */
@Component
public class Senhas {

    public static final int TAMANHO_MINIMO = 8;
    /** Limite do BCrypt, em bytes. */
    public static final int TAMANHO_MAXIMO_BYTES = 72;

    private final PasswordEncoder encoder;
    /** Hash de referência para gastar o mesmo tempo quando o usuário não existe. */
    private final String hashFicticio;

    public Senhas(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.hashFicticio = encoder.encode("senha-ficticia-para-tempo-constante");
    }

    /** Valida a política e devolve o hash para gravar. */
    public String hash(String senha) {
        validar(senha);
        return encoder.encode(senha);
    }

    public boolean confere(String senha, String hash) {
        if (senha == null || hash == null || senha.getBytes(StandardCharsets.UTF_8).length > TAMANHO_MAXIMO_BYTES) {
            encoder.matches("", hashFicticio);
            return false;
        }
        return encoder.matches(senha, hash);
    }

    /** Compara com um hash fictício: a resposta demora o mesmo com ou sem usuário. */
    public void simularVerificacao() {
        encoder.matches("", hashFicticio);
    }

    public static void validar(String senha) {
        if (senha == null || senha.length() < TAMANHO_MINIMO) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A senha deve ter pelo menos " + TAMANHO_MINIMO + " caracteres.");
        }
        if (senha.getBytes(StandardCharsets.UTF_8).length > TAMANHO_MAXIMO_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A senha é longa demais.");
        }
    }
}
