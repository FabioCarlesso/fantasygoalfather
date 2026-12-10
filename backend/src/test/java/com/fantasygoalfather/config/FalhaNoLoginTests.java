package com.fantasygoalfather.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.conta.ContaOidcUserService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/** Falha no login com Google volta para a tela de login do front com o motivo. */
class FalhaNoLoginTests {

    @Test
    void naoConvidadoVoltaParaLoginComErroAmigavel() throws Exception {
        MockHttpServletResponse resposta = new MockHttpServletResponse();

        SecurityConfig.falhaNoLogin().onAuthenticationFailure(
                new MockHttpServletRequest(),
                resposta,
                new OAuth2AuthenticationException(new OAuth2Error(ContaOidcUserService.ERRO_NAO_CONVIDADO)));

        assertThat(resposta.getRedirectedUrl()).isEqualTo("/login?erro=nao-convidado");
    }

    @Test
    void contaDesativadaVoltaComMotivoProprio() throws Exception {
        MockHttpServletResponse resposta = new MockHttpServletResponse();

        SecurityConfig.falhaNoLogin().onAuthenticationFailure(
                new MockHttpServletRequest(),
                resposta,
                new OAuth2AuthenticationException(new OAuth2Error(ContaOidcUserService.ERRO_DESATIVADO)));

        assertThat(resposta.getRedirectedUrl()).isEqualTo("/login?erro=desativado");
    }

    @Test
    void outraFalhaVoltaComErroGenerico() throws Exception {
        MockHttpServletResponse resposta = new MockHttpServletResponse();

        SecurityConfig.falhaNoLogin().onAuthenticationFailure(
                new MockHttpServletRequest(),
                resposta,
                new OAuth2AuthenticationException(new OAuth2Error("access_denied")));

        assertThat(resposta.getRedirectedUrl()).isEqualTo("/login?erro=falha");
    }
}
