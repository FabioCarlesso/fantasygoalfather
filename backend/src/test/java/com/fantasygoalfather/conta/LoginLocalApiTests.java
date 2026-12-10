package com.fantasygoalfather.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Login com usuário e senha, bloqueio por tentativas e ativação por link. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class LoginLocalApiTests {

    private static final String SENHA = "senha-certa-123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private TokenAcessoRepository tokens;

    @Autowired
    private Senhas senhas;

    @Autowired
    private LoginLocalService loginLocal;

    private Usuario joao;

    @BeforeEach
    void usuario() {
        joao = Usuario.cadastrado("joao", "joao@goalfather.test", "João", Papel.USER);
        joao.definirSenha(senhas.hash(SENHA));
        usuarios.save(joao);
    }

    @Test
    void opcoesInformamQueOGoogleEstaHabilitado() throws Exception {
        mvc.perform(get("/api/auth/opcoes")).andExpect(status().isOk()).andExpect(jsonPath("$.google").value(true));
    }

    @Test
    void loginComUsuarioESenhaAbreSessao() throws Exception {
        MockHttpSession sessao = new MockHttpSession();
        String idAntes = sessao.getId();

        MvcResult resultado = login("JOAO ", SENHA, sessao)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("João"))
                .andExpect(jsonPath("$.login").value("joao"))
                .andExpect(jsonPath("$.papel").value("USER"))
                .andReturn();

        MockHttpSession logada = (MockHttpSession) resultado.getRequest().getSession(false);
        assertThat(logada).isNotNull();
        assertThat(logada.getId()).as("troca o id da sessão").isNotEqualTo(idAntes);
        mvc.perform(get("/api/me").session(logada)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(joao.getId()));
        assertThat(joao.getUltimoAcesso()).isNotNull();
    }

    @Test
    void loginAceitaOEmail() throws Exception {
        login("Joao@Goalfather.test", SENHA, new MockHttpSession()).andExpect(status().isOk());
    }

    @Test
    void senhaErradaEUsuarioInexistenteTemAMesmaResposta() throws Exception {
        login("joao", "senha-errada-1", new MockHttpSession())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuário ou senha inválidos."));
        login("ninguem", SENHA, new MockHttpSession())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuário ou senha inválidos."));
    }

    @Test
    void loginSemTokenCsrfEhRecusado() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"joao\",\"senha\":\"" + SENHA + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cincoSenhasErradasBloqueiamPor15Minutos() throws Exception {
        for (int i = 1; i <= LoginLocalService.LIMITE_FALHAS; i++) {
            login("joao", "senha-errada-" + i, new MockHttpSession()).andExpect(status().isUnauthorized());
        }

        // Bloqueado: senha errada continua com a resposta genérica (não revela que a conta existe)...
        login("joao", "senha-errada-6", new MockHttpSession())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuário ou senha inválidos."));
        // ...e a senha certa não entra, mas fica sabendo do bloqueio.
        login("joao", SENHA, new MockHttpSession())
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Muitas tentativas com senha errada. Tente de novo em 15 minutos."));
        assertThat(joao.getBloqueadoAte()).isAfter(OffsetDateTime.now().plusMinutes(14));

        // Passado o bloqueio, a senha certa entra e zera o contador.
        ReflectionTestUtils.setField(joao, "bloqueadoAte", OffsetDateTime.now().minusSeconds(1));
        login("joao", SENHA, new MockHttpSession()).andExpect(status().isOk());
        assertThat(joao.getTentativasFalhas()).isZero();
    }

    @Test
    void contaDesativadaNaoEntraNemComASenhaCerta() throws Exception {
        joao.desativar();

        login("joao", SENHA, new MockHttpSession()).andExpect(status().isUnauthorized());
    }

    @Test
    void contaSemSenhaNaoEntraPorSenha() throws Exception {
        usuarios.save(Usuario.cadastrado("maria", null, "Maria", Papel.USER));

        login("maria", "qualquer-senha", new MockHttpSession()).andExpect(status().isUnauthorized());
    }

    @Test
    void ativacaoPorLinkDefineASenhaEJaEntra() throws Exception {
        Usuario maria = usuarios.save(Usuario.cadastrado("maria", null, "Maria", Papel.USER));
        String token = loginLocal.gerarLink(maria, null).token();

        mvc.perform(get("/api/auth/ativacao").param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Maria"))
                .andExpect(jsonPath("$.login").value("maria"))
                .andExpect(jsonPath("$.temSenha").value(false));

        MvcResult resultado = ativar(token, "minha-senha-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("maria"))
                .andReturn();
        MockHttpSession sessao = (MockHttpSession) resultado.getRequest().getSession(false);
        mvc.perform(get("/api/me").session(sessao)).andExpect(status().isOk());

        // Uso único.
        mvc.perform(get("/api/auth/ativacao").param("token", token)).andExpect(status().isNotFound());
        ativar(token, "outra-senha-1").andExpect(status().isNotFound());

        login("maria", "minha-senha-1", new MockHttpSession()).andExpect(status().isOk());
    }

    @Test
    void linkExpiradoOuSubstituidoNaoVale() throws Exception {
        Usuario maria = usuarios.save(Usuario.cadastrado("maria", null, "Maria", Papel.USER));
        String primeiro = loginLocal.gerarLink(maria, null).token();
        String segundo = loginLocal.gerarLink(maria, null).token();

        ativar(primeiro, "minha-senha-1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(AuthController.MENSAGEM_LINK_INVALIDO));

        tokens.save(new TokenAcesso(maria, LoginLocalService.hash("token-expirado"), TokenAcesso.Tipo.ATIVACAO,
                OffsetDateTime.now().minusMinutes(1), null));
        ativar("token-expirado", "minha-senha-1").andExpect(status().isNotFound());
        ativar(segundo, "minha-senha-1").andExpect(status().isOk());
        mvc.perform(get("/api/auth/ativacao").param("token", "token-inventado")).andExpect(status().isNotFound());
    }

    @Test
    void linkDeContaDesativadaNaoVale() throws Exception {
        String token = loginLocal.gerarLink(joao, null).token();
        joao.desativar();

        ativar(token, "minha-senha-1").andExpect(status().isNotFound());
    }

    @Test
    void desativarEReativarNaoRessuscitaOLinkPendente(@Autowired GestaoUsuariosService gestao) throws Exception {
        Usuario chefe = usuarios.save(Usuario.cadastrado("chefe", null, "Chefe", Papel.ADMIN));
        String token = loginLocal.gerarLink(joao, chefe).token();

        gestao.desativar(joao.getId(), chefe.getId());
        gestao.reativar(joao.getId());

        ativar(token, "minha-senha-1").andExpect(status().isNotFound());
    }

    @Test
    void ativacaoExigeSenhaDaPolitica() throws Exception {
        Usuario maria = usuarios.save(Usuario.cadastrado("maria", null, "Maria", Papel.USER));
        String token = loginLocal.gerarLink(maria, null).token();

        ativar(token, "curta")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A senha deve ter pelo menos 8 caracteres."));
        // O link continua valendo depois de uma senha recusada.
        ativar(token, "agora-sim-1").andExpect(status().isOk());
    }

    @Test
    void senhaETokenSoSaoGravadosComoHash() {
        Usuario maria = usuarios.save(Usuario.cadastrado("maria", null, "Maria", Papel.USER));
        String token = loginLocal.gerarLink(maria, null).token();

        assertThat(joao.getSenhaHash()).startsWith("{bcrypt}").doesNotContain(SENHA);
        assertThat(tokens.findByHash(token)).isEmpty();
        assertThat(tokens.findByHash(LoginLocalService.hash(token))).isPresent();
    }

    private ResultActions login(String usuario, String senha, MockHttpSession sessao) throws Exception {
        return mvc.perform(post("/api/auth/login")
                .session(sessao)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"" + usuario + "\",\"senha\":\"" + senha + "\"}"));
    }

    private ResultActions ativar(String token, String senha) throws Exception {
        return mvc.perform(post("/api/auth/ativar")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"senha\":\"" + senha + "\"}"));
    }
}
