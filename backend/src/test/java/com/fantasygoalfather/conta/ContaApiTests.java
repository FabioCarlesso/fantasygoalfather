package com.fantasygoalfather.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OAuth2LoginRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Endpoints de conta: /api/me, convites (ADMIN) e logout. */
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
    private ConviteRepository convites;

    @BeforeEach
    void usuarios() {
        usuarios.save(new Usuario("jogador@goalfather.test", "Jogador", "https://foto/j.png", Papel.USER));
        usuarios.save(new Usuario("chefe@goalfather.test", "Chefe", null, Papel.ADMIN));
    }

    @Test
    void meSemSessaoResponde401() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meDevolveOUsuarioLogado() throws Exception {
        mvc.perform(get("/api/me").with(logado("jogador@goalfather.test", Papel.USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Jogador"))
                .andExpect(jsonPath("$.email").value("jogador@goalfather.test"))
                .andExpect(jsonPath("$.foto").value("https://foto/j.png"))
                .andExpect(jsonPath("$.papel").value("USER"));
    }

    @Test
    void userRecebe403NaAreaAdmin() throws Exception {
        mvc.perform(get("/api/admin/convites").with(logado("jogador@goalfather.test", Papel.USER)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/convites")
                        .with(logado("jogador@goalfather.test", Papel.USER))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"novo@goalfather.test\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminGerenciaConvites() throws Exception {
        var admin = logado("chefe@goalfather.test", Papel.ADMIN);

        mvc.perform(post("/api/admin/convites")
                        .with(admin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Novo@Goalfather.test\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("novo@goalfather.test"))
                .andExpect(jsonPath("$.criadoPor").value("Chefe"));

        mvc.perform(post("/api/admin/convites")
                        .with(admin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"novo@goalfather.test\"}"))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/admin/convites")
                        .with(admin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nao-e-email\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/admin/convites").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("novo@goalfather.test"));

        Long id = convites.findAll().getFirst().getId();
        mvc.perform(delete("/api/admin/convites/{id}", id).with(admin).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/convites/{id}", id).with(admin).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void alteracaoSemTokenCsrfEhRecusada() throws Exception {
        mvc.perform(post("/api/admin/convites")
                        .with(logado("chefe@goalfather.test", Papel.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"novo@goalfather.test\"}"))
                .andExpect(status().isForbidden());
        assertThat(convites.count()).isZero();
    }

    @Test
    void logoutInvalidaASessao() throws Exception {
        MockHttpSession sessao = new MockHttpSession();

        mvc.perform(post("/logout").session(sessao).with(logado("jogador@goalfather.test", Papel.USER)).with(csrf()))
                .andExpect(status().isNoContent());

        assertThat(sessao.isInvalid()).isTrue();
    }

    @Test
    void respostaGravaCookieCsrfLegivelPeloFront() throws Exception {
        var resposta = mvc.perform(get("/api/me").with(logado("jogador@goalfather.test", Papel.USER)))
                .andReturn()
                .getResponse();

        assertThat(resposta.getCookie("XSRF-TOKEN")).isNotNull();
        assertThat(resposta.getCookie("XSRF-TOKEN").isHttpOnly()).isFalse();
    }

    private static OAuth2LoginRequestPostProcessor logado(String email, Papel papel) {
        return oauth2Login()
                .attributes(a -> a.put("email", email))
                .authorities(new SimpleGrantedAuthority(papel.authority()));
    }
}
