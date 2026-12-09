package com.fantasygoalfather.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fantasygoalfather.TestcontainersConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Regras de quem pode entrar na liga (convites e admins) e o adaptador OIDC do Google. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class ContaServiceTests {

    @Autowired
    private ContaService contas;

    @Autowired
    private ContaOidcUserService oidc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private ConviteRepository convites;

    @Test
    void convidadoEntraComoUserNoPrimeiroAcesso() {
        convites.save(new Convite("amigo@goalfather.test", null));

        Usuario usuario = contas.entrar("Amigo@Goalfather.test ", "Amigo da Silva", "https://foto/amigo.png");

        assertThat(usuario.getId()).isNotNull();
        assertThat(usuario.getEmail()).isEqualTo("amigo@goalfather.test");
        assertThat(usuario.getNome()).isEqualTo("Amigo da Silva");
        assertThat(usuario.getPapel()).isEqualTo(Papel.USER);
    }

    @Test
    void naoConvidadoEhBarradoSemCriarConta() {
        long antes = usuarios.count();

        assertThatThrownBy(() -> contas.entrar("intruso@exemplo.com", "Intruso", null))
                .isInstanceOf(NaoConvidadoException.class);

        assertThat(usuarios.count()).isEqualTo(antes);
        assertThat(usuarios.findByEmail("intruso@exemplo.com")).isEmpty();
    }

    @Test
    void emailDaListaDeAdminsEntraComoAdminSemConvite() {
        Usuario usuario = contas.entrar("chefe@goalfather.test", "Chefe", null);

        assertThat(usuario.getPapel()).isEqualTo(Papel.ADMIN);
    }

    @Test
    void quemJaTemContaContinuaEntrandoMesmoSemConviteEAtualizaNomeEFoto() {
        Convite convite = convites.save(new Convite("velho@goalfather.test", null));
        contas.entrar("velho@goalfather.test", "Nome Antigo", null);
        contas.removerConvite(convite.getId());

        Usuario usuario = contas.entrar("velho@goalfather.test", "Nome Novo", "https://foto/nova.png");

        assertThat(usuario.getNome()).isEqualTo("Nome Novo");
        assertThat(usuario.getFoto()).isEqualTo("https://foto/nova.png");
    }

    @Test
    void oidcConvertePapelEmAuthority() {
        convites.save(new Convite("oidc@goalfather.test", null));

        OidcUser principal = oidc.autorizar(google("oidc@goalfather.test", true));

        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_USER");
        assertThat(principal.getName()).isEqualTo("oidc@goalfather.test");
    }

    @Test
    void oidcRecusaNaoConvidadoComCodigoNaoConvidado() {
        assertThatThrownBy(() -> oidc.autorizar(google("fora@exemplo.com", true)))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo(ContaOidcUserService.ERRO_NAO_CONVIDADO);
        assertThat(usuarios.findByEmail("fora@exemplo.com")).isEmpty();
    }

    @Test
    void oidcRecusaEmailNaoVerificadoMesmoConvidado() {
        convites.save(new Convite("nao-verificado@goalfather.test", null));

        assertThatThrownBy(() -> oidc.autorizar(google("nao-verificado@goalfather.test", false)))
                .isInstanceOf(OAuth2AuthenticationException.class);
        assertThat(usuarios.findByEmail("nao-verificado@goalfather.test")).isEmpty();
    }

    private static OidcUser google(String email, boolean verificado) {
        Instant agora = Instant.now();
        OidcIdToken token = new OidcIdToken(
                "token",
                agora,
                agora.plusSeconds(60),
                Map.of(
                        "sub", "google-" + email,
                        "email", email,
                        "email_verified", verificado,
                        "name", "Fulano",
                        "picture", "https://foto/fulano.png"));
        return new DefaultOidcUser(List.of(), token, "email");
    }
}
