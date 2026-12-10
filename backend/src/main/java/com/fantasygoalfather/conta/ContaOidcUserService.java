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
 * Depois que o Google autentica, aplica as regras da liga: exige e-mail verificado e usuário ativo
 * com aquele e-mail (ou e-mail da lista de admins) e devolve o principal com o papel como authority.
 * A cada requisição o {@link SessaoUsuarioFilter} troca esse principal por um {@link UsuarioLogado}.
 */
@Component
public class ContaOidcUserService extends OidcUserService {

    /** Código de erro OAuth2 usado quando o e-mail não pode entrar na liga. */
    public static final String ERRO_NAO_CONVIDADO = "nao_convidado";

    /** Código de erro OAuth2 usado quando a conta do e-mail foi desativada pelo ADMIN. */
    public static final String ERRO_DESATIVADO = "conta_desativada";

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
            throw erro(ERRO_NAO_CONVIDADO, "E-mail não verificado", null);
        }
        Usuario usuario;
        try {
            usuario = contas.entrarComGoogle(google.getEmail(), google.getFullName(), google.getPicture());
        } catch (NaoConvidadoException e) {
            throw erro(e.isDesativado() ? ERRO_DESATIVADO : ERRO_NAO_CONVIDADO, e.getMessage(), e);
        }
        return new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(usuario.getPapel().authority())),
                google.getIdToken(),
                google.getUserInfo(),
                "email");
    }

    private static OAuth2AuthenticationException erro(String codigo, String descricao, Throwable causa) {
        OAuth2Error erro = new OAuth2Error(codigo, descricao, null);
        return causa == null ? new OAuth2AuthenticationException(erro) : new OAuth2AuthenticationException(erro, causa);
    }
}
