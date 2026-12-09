package com.fantasygoalfather.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

/**
 * CSRF para SPA (receita da documentação do Spring Security): o JS lê o token cru do cookie
 * {@code XSRF-TOKEN} e manda no cabeçalho; páginas renderizadas pelo servidor continuariam
 * usando o token mascarado (proteção BREACH).
 */
final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

    private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        xor.handle(request, response, csrfToken);
        // Carrega o token para que o cookie seja gravado já na primeira resposta.
        csrfToken.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        String cabecalho = request.getHeader(csrfToken.getHeaderName());
        return (StringUtils.hasText(cabecalho) ? plain : xor).resolveCsrfTokenValue(request, csrfToken);
    }
}
