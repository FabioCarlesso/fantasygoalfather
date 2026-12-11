package com.fantasygoalfather.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.SessaoUsuarioFilter;
import com.fantasygoalfather.conta.Usuario;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Auditoria das escritas em {@code /api/admin/**}: o que registra, o que nunca registra e a consulta. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class AuditoriaTests {

    private static final String USUARIOS = "/api/admin/usuarios";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private ObjectMapper json;

    private Usuario chefe;

    @BeforeEach
    void cenario() {
        limpar();
        chefe = usuarios.save(Usuario.cadastrado("auditoria.chefe", null, "Chefe", Papel.ADMIN));
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM auditoria_admin");
        jdbc.update("DELETE FROM token_acesso WHERE usuario_id IN (SELECT id FROM usuario WHERE login LIKE 'auditoria.%')");
        jdbc.update("DELETE FROM usuario WHERE login LIKE 'auditoria.%'");
    }

    @Test
    void registraAGestaoDeUsuariosSemOLinkDeAtivacao() throws Exception {
        String resposta = mvc.perform(post(USUARIOS).with(como(chefe)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\": \"Zé\", \"login\": \"auditoria.ze\", \"papel\": \"USER\", "
                                + "\"senha\": \"segredo-que-nao-vaza\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode corpo = json.readTree(resposta);
        String link = corpo.path("link").path("url").asText();
        assertThat(link).isNotBlank();
        long id = corpo.path("usuario").path("id").asLong();
        mvc.perform(post(USUARIOS + "/{id}/link", id).with(como(chefe)).with(csrf())).andExpect(status().isOk());

        mvc.perform(get("/api/admin/auditoria").with(como(chefe))).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].acao").value("POST /api/admin/usuarios/{id}/link"))
                .andExpect(jsonPath("$.content[0].caminho").value("/api/admin/usuarios/" + id + "/link"))
                .andExpect(jsonPath("$.content[1].acao").value("POST /api/admin/usuarios"))
                .andExpect(jsonPath("$.content[1].usuario").value("Chefe (auditoria.chefe)"))
                .andExpect(jsonPath("$.content[1].usuarioId").value(chefe.getId()))
                .andExpect(jsonPath("$.content[1].quando").isNotEmpty())
                .andExpect(jsonPath("$.content[1].resultado").value("SUCESSO"))
                .andExpect(jsonPath("$.content[1].statusHttp").value(201));

        String token = link.substring(link.indexOf('=') + 1);
        assertThat(jdbc.queryForObject("SELECT string_agg(a::text, ' ') FROM auditoria_admin a", String.class))
                .doesNotContain(token).doesNotContain("segredo-que-nao-vaza").doesNotContain("token");
    }

    @Test
    void registraFalhasComOMotivoSemRepetirOCorpo() throws Exception {
        // Recusa do próprio app: o motivo aparece.
        mvc.perform(post(USUARIOS + "/999999/desativar").with(como(chefe)).with(csrf()))
                .andExpect(status().isNotFound());
        // Validação e JSON inválido: só o tipo do erro (a mensagem do Spring repete o valor recusado).
        mvc.perform(post(USUARIOS).with(como(chefe)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"\", \"papel\": \"segredo-do-corpo\"}")).andExpect(status().isBadRequest());
        // Query string nunca vai para o log.
        mvc.perform(put("/api/admin/nao-existe?token=segredo-da-query").with(como(chefe)).with(csrf()))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/admin/auditoria?resultado=FALHA").with(como(chefe)))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].caminho").value("/api/admin/nao-existe"))
                .andExpect(jsonPath("$.content[1].detalhe").value("HttpMessageNotReadableException"))
                .andExpect(jsonPath("$.content[2].detalhe").value("Participante não encontrado."))
                .andExpect(jsonPath("$.content[2].statusHttp").value(404));
        assertThat(jdbc.queryForObject("SELECT string_agg(a::text, ' ') FROM auditoria_admin a", String.class))
                .doesNotContain("segredo");
    }

    @Test
    void registraQuemTentaSemPermissaoMasNaoLeiturasNemAnonimos() throws Exception {
        Usuario comum = usuarios.save(Usuario.cadastrado("auditoria.comum", null, "Comum", Papel.USER));
        mvc.perform(post(USUARIOS + "/1/desativar").with(como(comum)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(USUARIOS).with(como(chefe))).andExpect(status().isOk());
        mvc.perform(post(USUARIOS + "/1/desativar").with(csrf())).andExpect(status().isUnauthorized());
        // Sem o token CSRF também é recusa.
        mvc.perform(post(USUARIOS + "/1/desativar").with(como(chefe))).andExpect(status().isForbidden());

        mvc.perform(get("/api/admin/auditoria?size=1&page=1").with(como(chefe)))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].resultado").value("NEGADO"))
                .andExpect(jsonPath("$.content[0].usuario").value(startsWith("Comum")));
        mvc.perform(get("/api/admin/auditoria").with(como(comum))).andExpect(status().isForbidden());
    }

    private static RequestPostProcessor como(Usuario usuario) {
        return authentication(SessaoUsuarioFilter.autenticar(usuario));
    }
}
