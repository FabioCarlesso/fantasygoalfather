package com.fantasygoalfather.conta;

import static com.fantasygoalfather.conta.ContaApiTests.local;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Gestão de usuários pelo ADMIN: cadastro com link, edição, desativação e proteções do último ADMIN. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class UsuarioAdminApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private GestaoUsuariosService gestao;

    private Usuario chefe;
    private Usuario jogador;

    @BeforeEach
    void usuarios() {
        chefe = usuarios.save(Usuario.cadastrado("chefe", null, "Chefe", Papel.ADMIN));
        jogador = usuarios.save(Usuario.cadastrado("jogador", "jogador@goalfather.test", "Jogador", Papel.USER));
    }

    @Test
    void semSessaoResponde401EUserRecebe403() throws Exception {
        mvc.perform(get("/api/admin/usuarios")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/usuarios/{id}/desativar", chefe.getId()).with(local(jogador)).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(chefe.isAtivo()).isTrue();
    }

    @Test
    void adminCadastraERecebeLinkQueAtivaAConta() throws Exception {
        String resposta = criar("{\"nome\":\"Zé\",\"login\":\"Ze.Silva\",\"papel\":\"USER\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.login").value("ze.silva"))
                .andExpect(jsonPath("$.usuario.email").isEmpty())
                .andExpect(jsonPath("$.usuario.situacao").value("AGUARDANDO_ATIVACAO"))
                .andExpect(jsonPath("$.link.expiraEm").exists())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String url = JsonPath.read(resposta, "$.link.url");
        assertThat(url).startsWith("http://localhost/ativar?token=");
        String token = url.substring(url.indexOf("token=") + "token=".length());

        mvc.perform(post("/api/auth/ativar")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"senha\":\"senha-do-ze\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/usuarios").with(local(chefe)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.login == 'ze.silva')].situacao").value("ATIVO"))
                .andExpect(jsonPath("$[?(@.login == 'ze.silva')].temSenha").value(true));
    }

    @Test
    void cadastroValidaCamposEDuplicidade() throws Exception {
        criar("{\"nome\":\"Sem login\",\"papel\":\"USER\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe o usuário ou o e-mail."));
        criar("{\"nome\":\"Login ruim\",\"login\":\"a b\",\"papel\":\"USER\"}").andExpect(status().isBadRequest());
        criar("{\"nome\":\"E-mail ruim\",\"email\":\"nao-e-email\",\"papel\":\"USER\"}").andExpect(status().isBadRequest());
        criar("{\"nome\":\"\",\"login\":\"vazio\",\"papel\":\"USER\"}").andExpect(status().isBadRequest());
        criar("{\"nome\":\"Outro\",\"login\":\"JOGADOR\",\"papel\":\"USER\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Já existe um participante com este usuário."));
        criar("{\"nome\":\"Outro\",\"email\":\"Jogador@goalfather.test\",\"papel\":\"USER\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void adminEditaNomeLoginEmailEPapel() throws Exception {
        mvc.perform(put("/api/admin/usuarios/{id}", jogador.getId())
                        .with(local(chefe))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Jogador Novo\",\"login\":\"craque\",\"email\":\"\",\"papel\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Jogador Novo"))
                .andExpect(jsonPath("$.login").value("craque"))
                .andExpect(jsonPath("$.email").isEmpty())
                .andExpect(jsonPath("$.papel").value("ADMIN"));

        mvc.perform(put("/api/admin/usuarios/{id}", 999_999)
                        .with(local(chefe))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"X\",\"login\":\"xis\",\"papel\":\"USER\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminNaoSeRebaixaNemSeDesativa() throws Exception {
        mvc.perform(put("/api/admin/usuarios/{id}", chefe.getId())
                        .with(local(chefe))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Chefe\",\"login\":\"chefe\",\"papel\":\"USER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Você não pode tirar o seu próprio papel de ADMIN."));

        mvc.perform(post("/api/admin/usuarios/{id}/desativar", chefe.getId()).with(local(chefe)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Você não pode desativar a sua própria conta."));
    }

    @Test
    void adminDesativaOutroAdminQuandoHaMaisDeUm() throws Exception {
        Usuario outro = usuarios.save(Usuario.cadastrado("outro", null, "Outro", Papel.ADMIN));

        mvc.perform(post("/api/admin/usuarios/{id}/desativar", outro.getId()).with(local(chefe)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("DESATIVADO"));
    }

    /** Pela API o ADMIN logado já é um ADMIN ativo; a trava do serviço cobre qualquer outro chamador. */
    @Test
    void ultimoAdminAtivoNaoPodeSerDesativadoNemRebaixado() {
        Usuario vice = Usuario.cadastrado("vice", null, "Vice", Papel.ADMIN);
        vice.desativar();
        usuarios.save(vice);

        assertThatThrownBy(() -> gestao.desativar(chefe.getId(), jogador.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("A liga precisa de pelo menos um ADMIN ativo.");
        assertThatThrownBy(() -> gestao.editar(
                        chefe.getId(), new GestaoUsuariosService.DadosUsuario("Chefe", "chefe", null, Papel.USER), jogador.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("A liga precisa de pelo menos um ADMIN ativo.");
        assertThat(chefe.isAtivo()).isTrue();
        assertThat(chefe.getPapel()).isEqualTo(Papel.ADMIN);
    }

    @Test
    void desativarEReativar() throws Exception {
        mvc.perform(post("/api/admin/usuarios/{id}/desativar", jogador.getId()).with(local(chefe)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("DESATIVADO"));

        mvc.perform(post("/api/admin/usuarios/{id}/link", jogador.getId()).with(local(chefe)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Reative a conta antes de gerar um link."));

        mvc.perform(post("/api/admin/usuarios/{id}/reativar", jogador.getId()).with(local(chefe)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("AGUARDANDO_ATIVACAO"));
    }

    @Test
    void novoLinkInvalidaOAnterior() throws Exception {
        String primeiro = token(mvc.perform(post("/api/admin/usuarios/{id}/link", jogador.getId())
                        .with(local(chefe))
                        .with(csrf()))
                .andExpect(status().isOk()));
        String segundo = token(mvc.perform(post("/api/admin/usuarios/{id}/link", jogador.getId())
                        .with(local(chefe))
                        .with(csrf()))
                .andExpect(status().isOk()));

        mvc.perform(get("/api/auth/ativacao").param("token", primeiro)).andExpect(status().isNotFound());
        mvc.perform(get("/api/auth/ativacao").param("token", segundo)).andExpect(status().isOk());
    }

    @Test
    void linkUsaOEnderecoDoFrontAtrasDoProxy() throws Exception {
        String url = JsonPath.read(
                mvc.perform(post("/api/admin/usuarios/{id}/link", jogador.getId())
                                .with(local(chefe))
                                .with(csrf())
                                .header("X-Forwarded-Proto", "https")
                                .header("X-Forwarded-Host", "goalfather.example"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.link.url");

        assertThat(url).startsWith("https://goalfather.example/ativar?token=");
    }

    private ResultActions criar(String json) throws Exception {
        return mvc.perform(post("/api/admin/usuarios")
                .with(local(chefe))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static String token(ResultActions resultado) throws Exception {
        String url = JsonPath.read(resultado.andReturn().getResponse().getContentAsString(), "$.link.url");
        return url.substring(url.indexOf("token=") + "token=".length());
    }
}
