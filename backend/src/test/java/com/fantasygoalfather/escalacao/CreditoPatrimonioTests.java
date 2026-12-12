package com.fantasygoalfather.escalacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.SessaoUsuarioFilter;
import com.fantasygoalfather.conta.Usuario;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Crédito de patrimônio (#64): o ADMIN dá o mesmo valor a todos os times. Entra no patrimônio na hora (mercado
 * aberto) ou na rodada seguinte (fechado), vai para o patrimônio gravado uma única vez na consolidação, vale para
 * quem cria o time depois e pode ser estornado até a rodada consolidar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RelogioDeTeste.Config.class})
@ActiveProfiles("test")
class CreditoPatrimonioTests {

    private static final OffsetDateTime INICIO = OffsetDateTime.parse("2027-01-27T12:00:00Z");
    private static final OffsetDateTime FECHAMENTO = INICIO.plusHours(2);
    private static final String CREDITOS = "/api/admin/patrimonio/creditos";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RelogioDeTeste relogio;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private TemporadaRepository temporadas;

    @Autowired
    private RodadaRepository rodadas;

    @Autowired
    private CicloTimesEscalacao ciclo;

    private Usuario chefe;
    private Usuario ana;
    private Usuario beto;
    private Rodada r1;
    private Rodada r2;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE time_rodada, escalacao_atleta, escalacao, time, atleta_rodada, partida, atleta, rodada,"
                + " clube CASCADE");
        jdbc.update("DELETE FROM credito_patrimonio");
        jdbc.update("DELETE FROM auditoria_admin");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@credito.test'");
        relogio.ajustar(INICIO);
    }

    @BeforeEach
    void cenario() throws Exception {
        chefe = usuarios.save(Usuario.doGoogle("chefe@credito.test", "Chefe", null, Papel.ADMIN));
        ana = usuarios.save(Usuario.doGoogle("ana@credito.test", "Ana", null, Papel.USER));
        beto = usuarios.save(Usuario.doGoogle("beto@credito.test", "Beto", null, Papel.USER));
        Temporada temporada = temporadas.findByAtualTrue().orElseThrow();
        r1 = rodadas.save(new Rodada(temporada, 1, StatusRodada.ABERTO, FECHAMENTO));
        r2 = rodadas.save(new Rodada(temporada, 2, StatusRodada.ABERTO, FECHAMENTO.plusDays(7)));
        criarTime(ana, "Time da Ana");
    }

    @Test
    void comOMercadoAbertoOCreditoValeNaHoraParaTodosInclusiveQuemCriaOTimeDepois() throws Exception {
        criar("{\"valor\": 10, \"motivo\": \"  Patrocínio Empresa XYZ \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor").value(10.0))
                .andExpect(jsonPath("$.motivo").value("Patrocínio Empresa XYZ"))
                .andExpect(jsonPath("$.rodada").value(1))
                .andExpect(jsonPath("$.criadoPor").value("Chefe"))
                .andExpect(jsonPath("$.situacao").value("VALE"));

        mvc.perform(get("/api/times/meu/escalacao").with(como(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patrimonio").value(110.0))
                .andExpect(jsonPath("$.saldo").value(110.0))
                .andExpect(jsonPath("$.creditos", hasSize(1)))
                .andExpect(jsonPath("$.creditos[0].motivo").value("Patrocínio Empresa XYZ"));
        mvc.perform(get("/api/times/meu").with(como(ana))).andExpect(jsonPath("$.patrimonio").value(110.0));

        // O Beto cria o time depois do crédito e recebe também.
        criarTime(beto, "Time do Beto");
        mvc.perform(get("/api/times/meu").with(como(beto))).andExpect(jsonPath("$.patrimonio").value(110.0));

        mvc.perform(get(CREDITOS).with(como(chefe)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rodadaDoNovo").value(1))
                .andExpect(jsonPath("$.times").value(2))
                .andExpect(jsonPath("$.creditos", hasSize(1)));
    }

    @Test
    void comOMercadoFechadoOCreditoValeParaARodadaSeguinte() throws Exception {
        relogio.ajustar(FECHAMENTO.plusMinutes(1));
        mvc.perform(get(CREDITOS).with(como(chefe))).andExpect(jsonPath("$.rodadaDoNovo").value(2));
        criar("{\"valor\": 5.5, \"motivo\": \"Bônus\"}").andExpect(jsonPath("$.rodada").value(2));

        // A escalação da rodada 1 já não muda: o patrimônio dela continua o mesmo.
        mvc.perform(get("/api/times/meu/escalacao").with(como(ana)))
                .andExpect(jsonPath("$.patrimonio").value(100.0))
                .andExpect(jsonPath("$.creditos", hasSize(0)));
        assertThat(patrimonioAntes(r2)).isEqualByComparingTo("105.50");

        // A consolidação da rodada 1 não inclui o crédito da 2; a rodada 2 recebe por cima do gravado.
        consolidar(r1);
        assertThat(gravado(r1)).isEqualByComparingTo("100.00");
        assertThat(patrimonioAntes(r2)).isEqualByComparingTo("105.50");
    }

    @Test
    void aConsolidacaoGravaOCreditoUmaVezEDepoisNaoDaParaEstornar() throws Exception {
        Long id = idDe(criar("{\"valor\": 10, \"motivo\": \"Patrocínio\"}"));

        consolidar(r1);
        // Sem escalação: 100 + 10 de crédito. A rodada 2 parte do gravado, sem somar o crédito de novo.
        assertThat(gravado(r1)).isEqualByComparingTo("110.00");
        assertThat(patrimonioAntes(r2)).isEqualByComparingTo("110.00");
        consolidar(r1);
        assertThat(gravado(r1)).isEqualByComparingTo("110.00");

        estornar(id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("já foi consolidada")));
        mvc.perform(get(CREDITOS).with(como(chefe))).andExpect(jsonPath("$.creditos[0].situacao")
                .value("CONSOLIDADO"));
    }

    @Test
    void estornoAntesDaConsolidacaoTiraOCreditoDeTodos() throws Exception {
        Long id = idDe(criar("{\"valor\": 10, \"motivo\": \"Engano\"}"));
        assertThat(patrimonioAntes(r1)).isEqualByComparingTo("110.00");

        estornar(id).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ESTORNADO"))
                .andExpect(jsonPath("$.estornadoEm").isNotEmpty());
        mvc.perform(get("/api/times/meu/escalacao").with(como(ana)))
                .andExpect(jsonPath("$.patrimonio").value(100.0))
                .andExpect(jsonPath("$.creditos", hasSize(0)));

        estornar(id).andExpect(status().isConflict());
        estornar(999_999L).andExpect(status().isNotFound());

        // Criar e estornar ficam na auditoria, com quem fez.
        assertThat(jdbc.queryForList("SELECT acao FROM auditoria_admin WHERE usuario_id = ? AND resultado = 'SUCESSO'"
                + " ORDER BY id", String.class, chefe.getId()))
                .containsExactly("POST " + CREDITOS, "POST " + CREDITOS + "/{id}/estorno");
    }

    @Test
    void comARodadaEmApuracaoNaoDaMaisParaEstornar() throws Exception {
        Long id = idDe(criar("{\"valor\": 10, \"motivo\": \"Patrocínio\"}"));
        mvc.perform(get(CREDITOS).with(como(chefe))).andExpect(jsonPath("$.creditos[0].estornavel").value(true));

        // A consolidação roda durante a apuração: estornar agora poderia valer só para parte dos times.
        jdbc.update("UPDATE rodada SET status = 'EM_APURACAO' WHERE id = ?", r1.getId());
        mvc.perform(get(CREDITOS).with(como(chefe)))
                .andExpect(jsonPath("$.creditos[0].situacao").value("VALE"))
                .andExpect(jsonPath("$.creditos[0].estornavel").value(false));
        estornar(id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("em apuração")));
    }

    @Test
    void temporadaEncerradaNaoAceitaCredito() throws Exception {
        jdbc.update("UPDATE rodada SET status = 'CONSOLIDADA'");
        mvc.perform(get(CREDITOS).with(como(chefe))).andExpect(jsonPath("$.rodadaDoNovo").doesNotExist());
        criar("{\"valor\": 10, \"motivo\": \"Tarde demais\"}").andExpect(status().isConflict());
    }

    @Test
    void validaOPedidoESoOAdminDaCredito() throws Exception {
        criar("{\"valor\": 0, \"motivo\": \"Zero\"}").andExpect(status().isBadRequest());
        criar("{\"valor\": -5, \"motivo\": \"Negativo\"}").andExpect(status().isBadRequest());
        criar("{\"valor\": 1.234, \"motivo\": \"Três casas\"}").andExpect(status().isBadRequest());
        criar("{\"valor\": 10, \"motivo\": \"   \"}").andExpect(status().isBadRequest());
        criar("{\"motivo\": \"Sem valor\"}").andExpect(status().isBadRequest());

        mvc.perform(get(CREDITOS).with(como(ana))).andExpect(status().isForbidden());
        mvc.perform(post(CREDITOS).with(como(ana)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\": 10, \"motivo\": \"Eu mesma\"}")).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM credito_patrimonio", Integer.class)).isZero();
    }

    private ResultActions criar(String corpo) throws Exception {
        return mvc.perform(post(CREDITOS).with(como(chefe)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo));
    }

    private ResultActions estornar(Long id) throws Exception {
        return mvc.perform(post(CREDITOS + "/" + id + "/estorno").with(como(chefe)).with(csrf()));
    }

    private static Long idDe(ResultActions resposta) throws Exception {
        String json = resposta.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void consolidar(Rodada rodada) {
        ciclo.consolidar(rodadas.findById(rodada.getId()).orElseThrow());
        jdbc.update("UPDATE rodada SET status = 'CONSOLIDADA' WHERE id = ?", rodada.getId());
    }

    private BigDecimal gravado(Rodada rodada) {
        return jdbc.queryForObject("""
                SELECT tr.patrimonio FROM time_rodada tr JOIN time t ON t.id = tr.time_id
                WHERE tr.rodada_id = ? AND t.usuario_id = ?
                """, BigDecimal.class, rodada.getId(), ana.getId());
    }

    private BigDecimal patrimonioAntes(Rodada rodada) throws Exception {
        String json = mvc.perform(get("/api/times/meu").with(como(ana))).andReturn().getResponse()
                .getContentAsString();
        // O cabeçalho (/api/times/meu) mostra o patrimônio atual; para uma rodada específica, a do time.
        Long timeId = ((Number) JsonPath.read(json, "$.id")).longValue();
        String escalacao = mvc.perform(get("/api/times/" + timeId + "/rodadas/" + rodada.getNumero())
                .with(como(ana))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new BigDecimal(JsonPath.read(escalacao, "$.patrimonio").toString());
    }

    private void criarTime(Usuario usuario, String nome) throws Exception {
        mvc.perform(put("/api/times/meu").with(como(usuario)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"" + nome + "\"}")).andExpect(status().isCreated());
    }

    private static RequestPostProcessor como(Usuario usuario) {
        return authentication(SessaoUsuarioFilter.autenticar(usuario));
    }
}
