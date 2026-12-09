package com.fantasygoalfather.conta;

import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/**
 * Depois que o Google autentica, aplica as regras da liga: exige e-mail verificado e convite,
 * cria ou atualiza o {@link Usuario} e devolve o principal com o papel como authority.
 */
@Component
public class ContaOidcUserService extends OidcUserService {

    /** Código de erro OAuth2 usado quando o e-mail não pode entrar na liga. */
    public static final String ERRO_NAO_CONVIDADO = "nao_convidado";

    private final ContaService contas;

    public ContaOidcUserService(ContaService contas) {
        this.contas = contas;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        return autorizar(super.loadUser(request));
    }

    /** Separado de {@link #loadUser} para ser testável sem falar com o Google. */
    OidcUser autorizar(OidcUser google) {
        if (!Boolean.TRUE.equals(google.getEmailVerified())) {
            throw naoConvidado("E-mail não verificado", null);
        }
        Usuario usuario;
        try {
            usuario = contas.entrar(google.getEmail(), google.getFullName(), google.getPicture());
        } catch (NaoConvidadoException e) {
            throw naoConvidado(e.getMessage(), e);
        }
        return new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(usuario.getPapel().authority())),
                google.getIdToken(),
                google.getUserInfo(),
                "email");
    }

    private static OAuth2AuthenticationException naoConvidado(String descricao, Throwable causa) {
        OAuth2Error erro = new OAuth2Error(ERRO_NAO_CONVIDADO, descricao, null);
        return causa == null ? new OAuth2AuthenticationException(erro) : new OAuth2AuthenticationException(erro, causa);
    }
}
