package com.fantasygoalfather.conta;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Normalização e validação de login (nome de usuário) e e-mail. */
final class Identificacao {

    /** Mesma regra da constraint {@code ck_usuario_login}. */
    static final Pattern LOGIN = Pattern.compile("^[a-z0-9._-]{3,40}$");

    private Identificacao() {}

    /** E-mail sem espaços e em minúsculas; {@code null} se vazio. */
    static String email(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /** Login sem espaços e em minúsculas; {@code null} se vazio. */
    static String login(String login) {
        if (login == null || login.isBlank()) {
            return null;
        }
        return login.strip().toLowerCase(Locale.ROOT);
    }

    /** Valida um login já normalizado (400 se fora do padrão). */
    static String validarLogin(String login) {
        if (login != null && !LOGIN.matcher(login).matches()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O usuário deve ter de 3 a 40 caracteres: letras minúsculas, números, ponto, hífen ou sublinhado.");
        }
        return login;
    }
}
