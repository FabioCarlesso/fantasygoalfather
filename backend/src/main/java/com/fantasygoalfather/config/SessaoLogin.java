package com.fantasygoalfather.config;

import com.fantasygoalfather.conta.SessaoUsuarioFilter;
import com.fantasygoalfather.conta.Usuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

/**
 * Abre a sessão do login com usuário e senha (e da ativação por link), com as mesmas proteções que o
 * Spring aplica no login com Google: troca o id da sessão (contra session fixation), renova o token
 * CSRF e grava o {@link SecurityContext} na sessão.
 */
@Component
public class SessaoLogin {

    private final SessionAuthenticationStrategy estrategia;
    private final SecurityContextRepository contextos;

    public SessaoLogin(CsrfTokenRepository csrfTokens, SecurityContextRepository contextos) {
        CsrfAuthenticationStrategy csrf = new CsrfAuthenticationStrategy(csrfTokens);
        // Grava o token novo já nesta resposta, para o próximo POST do front.
        csrf.setRequestHandler(new SpaCsrfTokenRequestHandler());
        this.estrategia = new CompositeSessionAuthenticationStrategy(
                List.of(new ChangeSessionIdAuthenticationStrategy(), csrf));
        this.contextos = contextos;
    }

    public void iniciar(Usuario usuario, HttpServletRequest request, HttpServletResponse response) {
        Authentication autenticacao = SessaoUsuarioFilter.autenticar(usuario);
        estrategia.onAuthentication(autenticacao, request, response);
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(autenticacao);
        SecurityContextHolder.setContext(contexto);
        // Garante a sessão antes de gravar o contexto nela.
        request.getSession(true);
        contextos.saveContext(contexto, request, response);
    }
}
