package com.fantasygoalfather.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/** /api/me, troca de senha, logout e a conferência da conta a cada requisição. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class ContaApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private Senhas senhas;

    private Usuario jogador;
    private Usuario chefe;

    @BeforeEach
    void usuarios() {
        jogador = usuarios.save(Usuario.doGoogle("jogador@goalfather.test", "Jogador", "https://foto/j.png", Papel.USER));
        chefe = usuarios.save(Usuario.doGoogle("chefe@goalfather.test", "Chefe", null, Papel.ADMIN));
    }

    @Test
    void meSemSessaoResponde401() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meDevolveOUsuarioLogadoPeloGoogle() throws Exception {
        mvc.perform(get("/api/me").with(google(jogador, Papel.USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Jogador"))
                .andExpect(jsonPath("$.email").value("jogador@goalfather.test"))
                .andExpect(jsonPath("$.foto").value("https://foto/j.png"))
                .andExpect(jsonPath("$.papel").value("USER"))
                .andExpect(jsonPath("$.temSenha").value(false));
    }

    @Test
    void meDevolveOUsuarioLogadoComSenha() throws Exception {
        mvc.perform(get("/api/me").with(local(chefe)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chefe.getId()))
                .andExpect(jsonPath("$.papel").value("ADMIN"));
    }

    @Test
    void userRecebe403NaAreaAdmin() throws Exception {
        mvc.perform(get("/api/admin/usuarios").with(google(jogador, Papel.USER)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/usuarios").with(local(jogador))).andExpect(status().isForbidden());
    }

    @Test
    void papelVemDoBancoENaoDaSessao() throws Exception {
        // A sessão diz ADMIN, mas o banco diz USER: vale o banco.
        mvc.perform(get("/api/admin/usuarios").with(google(jogador, Papel.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void contaDesativadaPerdeASessaoNaRequisicaoSeguinte() throws Exception {
        MockHttpSession sessao = new MockHttpSession();
        mvc.perform(get("/api/me").session(sessao).with(local(jogador))).andExpect(status().isOk());

        jogador.desativar();
        usuarios.flush();

        mvc.perform(get("/api/me").session(sessao).with(local(jogador))).andExpect(status().isUnauthorized());
        assertThat(sessao.isInvalid()).isTrue();
    }

    @Test
    void sessaoDoGoogleSemIdDeUsuarioNaoAutentica() throws Exception {
        mvc.perform(get("/api/me").with(oauth2Login().attributes(a -> a.put("email", "jogador@goalfather.test"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sessaoDoGoogleFicaLigadaAoIdMesmoSeOEmailMudarDeDono() throws Exception {
        MockHttpSession sessao = new MockHttpSession();
        // O ADMIN troca o e-mail do jogador e dá o e-mail antigo a outra pessoa, que é ADMIN.
        jogador.editar("jogador", "novo@goalfather.test", "Jogador", Papel.USER);
        usuarios.saveAndFlush(jogador);
        usuarios.saveAndFlush(Usuario.cadastrado("outro", "jogador@goalfather.test", "Outro", Papel.ADMIN));

        mvc.perform(get("/api/me").session(sessao).with(google(jogador, Papel.USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(jogador.getId()))
                .andExpect(jsonPath("$.papel").value("USER"));
    }

    @Test
    void quemSoEntravaPeloGoogleDefineASenhaSemInformarAAtual() throws Exception {
        mvc.perform(post("/api/me/senha")
                        .with(local(jogador))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novaSenha\":\"senha-nova-123\"}"))
                .andExpect(status().isNoContent());

        assertThat(senhas.confere("senha-nova-123", usuarios.findById(jogador.getId()).orElseThrow().getSenhaHash()))
                .isTrue();
    }

    @Test
    void trocarASenhaInvalidaOLinkPendente(@Autowired LoginLocalService loginLocal) throws Exception {
        String token = loginLocal.gerarLink(jogador, chefe).token();

        mvc.perform(post("/api/me/senha")
                        .with(local(jogador))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novaSenha\":\"senha-nova-123\"}"))
                .andExpect(status().isNoContent());

        assertThat(loginLocal.consultarLink(token)).isEmpty();
    }

    @Test
    void trocaDeSenhaExigeASenhaAtualEAPolitica() throws Exception {
        jogador.definirSenha(senhas.hash("senha-antiga-1"));
        usuarios.flush();

        mvc.perform(post("/api/me/senha")
                        .with(local(jogador))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senhaAtual\":\"errada-errada\",\"novaSenha\":\"senha-nova-123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A senha atual não confere."));

        mvc.perform(post("/api/me/senha")
                        .with(local(jogador))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senhaAtual\":\"senha-antiga-1\",\"novaSenha\":\"curta\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/me/senha")
                        .with(local(jogador))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senhaAtual\":\"senha-antiga-1\",\"novaSenha\":\"senha-nova-123\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void alteracaoSemTokenCsrfEhRecusada() throws Exception {
        mvc.perform(post("/api/me/senha")
                        .with(local(jogador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novaSenha\":\"senha-nova-123\"}"))
                .andExpect(status().isForbidden());
        assertThat(usuarios.findById(jogador.getId()).orElseThrow().temSenha()).isFalse();
    }

    @Test
    void logoutInvalidaASessao() throws Exception {
        MockHttpSession sessao = new MockHttpSession();

        mvc.perform(post("/logout").session(sessao).with(google(jogador, Papel.USER)).with(csrf()))
                .andExpect(status().isNoContent());

        assertThat(sessao.isInvalid()).isTrue();
    }

    @Test
    void logoutDoLoginComSenhaInvalidaASessao() throws Exception {
        MockHttpSession sessao = new MockHttpSession();

        mvc.perform(post("/logout").session(sessao).with(local(jogador)).with(csrf()))
                .andExpect(status().isNoContent());

        assertThat(sessao.isInvalid()).isTrue();
    }

    /** Sessão do Google como o {@link ContaOidcUserService} a monta (e-mail antigo + id do usuário). */
    static RequestPostProcessor google(Usuario usuario, Papel papel) {
        return oauth2Login()
                .attributes(a -> {
                    a.put("email", "jogador@goalfather.test");
                    a.put(ContaOidcUserService.ATRIBUTO_USUARIO_ID, usuario.getId());
                })
                .authorities(new SimpleGrantedAuthority(papel.authority()));
    }

    static RequestPostProcessor local(Usuario usuario) {
        return authentication(SessaoUsuarioFilter.autenticar(usuario));
    }
}
