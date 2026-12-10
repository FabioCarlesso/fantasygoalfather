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

/** Quem pode entrar pelo Google (usuário ativo cadastrado ou e-mail de admin) e o adaptador OIDC. */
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

    @Test
    void cadastradoPeloAdminEntraPeloGoogleEMantemONomeDoAdmin() {
        usuarios.save(Usuario.cadastrado("amigo", "amigo@goalfather.test", "Amigão", Papel.USER));

        Usuario usuario = contas.entrarComGoogle("Amigo@Goalfather.test ", "Amigo da Silva", "https://foto/amigo.png");

        assertThat(usuario.getLogin()).isEqualTo("amigo");
        assertThat(usuario.getNome()).isEqualTo("Amigão");
        assertThat(usuario.getFoto()).isEqualTo("https://foto/amigo.png");
        assertThat(usuario.getPapel()).isEqualTo(Papel.USER);
        assertThat(usuario.getUltimoAcesso()).isNotNull();
        assertThat(usuario.situacao()).isEqualTo(Usuario.Situacao.ATIVO);
    }

    @Test
    void emailSemCadastroEhBarradoSemCriarConta() {
        long antes = usuarios.count();

        assertThatThrownBy(() -> contas.entrarComGoogle("intruso@exemplo.com", "Intruso", null))
                .isInstanceOf(NaoConvidadoException.class);

        assertThat(usuarios.count()).isEqualTo(antes);
        assertThat(usuarios.findByEmail("intruso@exemplo.com")).isEmpty();
    }

    @Test
    void contaDesativadaNaoEntraPeloGoogle() {
        Usuario usuario = Usuario.cadastrado(null, "fora@goalfather.test", "Fora", Papel.USER);
        usuario.desativar();
        usuarios.save(usuario);

        assertThatThrownBy(() -> contas.entrarComGoogle("fora@goalfather.test", "Fora", null))
                .isInstanceOfSatisfying(NaoConvidadoException.class, e -> assertThat(e.isDesativado()).isTrue());
    }

    @Test
    void emailDaListaDeAdminsEntraComoAdminSemCadastro() {
        Usuario usuario = contas.entrarComGoogle("chefe@goalfather.test", "Chefe", null);

        assertThat(usuario.getPapel()).isEqualTo(Papel.ADMIN);
        assertThat(usuario.getNome()).isEqualTo("Chefe");
    }

    @Test
    void oidcConvertePapelEmAuthority() {
        usuarios.save(Usuario.cadastrado(null, "oidc@goalfather.test", "Oidc", Papel.USER));

        OidcUser principal = oidc.autorizar(google("oidc@goalfather.test", true));

        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_USER");
        assertThat(principal.getName()).isEqualTo("oidc@goalfather.test");
        assertThat((Object) principal.getAttribute(ContaOidcUserService.ATRIBUTO_USUARIO_ID))
                .isEqualTo(usuarios.findByEmail("oidc@goalfather.test").orElseThrow().getId());
    }

    @Test
    void oidcRecusaSemCadastroComCodigoNaoConvidado() {
        assertThatThrownBy(() -> oidc.autorizar(google("fora@exemplo.com", true)))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo(ContaOidcUserService.ERRO_NAO_CONVIDADO);
        assertThat(usuarios.findByEmail("fora@exemplo.com")).isEmpty();
    }

    @Test
    void oidcRecusaContaDesativadaComCodigoProprio() {
        Usuario usuario = Usuario.cadastrado(null, "desligado@goalfather.test", "Desligado", Papel.USER);
        usuario.desativar();
        usuarios.save(usuario);

        assertThatThrownBy(() -> oidc.autorizar(google("desligado@goalfather.test", true)))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo(ContaOidcUserService.ERRO_DESATIVADO);
    }

    @Test
    void oidcRecusaEmailNaoVerificadoMesmoCadastrado() {
        usuarios.save(Usuario.cadastrado(null, "nao-verificado@goalfather.test", "Nv", Papel.USER));

        assertThatThrownBy(() -> oidc.autorizar(google("nao-verificado@goalfather.test", false)))
                .isInstanceOf(OAuth2AuthenticationException.class);
        assertThat(usuarios.findByEmail("nao-verificado@goalfather.test").orElseThrow().getUltimoAcesso()).isNull();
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
