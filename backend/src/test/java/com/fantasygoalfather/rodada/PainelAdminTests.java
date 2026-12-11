package com.fantasygoalfather.rodada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.ingestao.ApiFootballFalso;
import com.fantasygoalfather.ingestao.GravacaoCatalogo;
import com.fantasygoalfather.ingestao.ProvedorDados.ClubeExterno;
import com.fantasygoalfather.ingestao.ProvedorDados.PartidaExterna;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Painel do ADMIN (#22) de ponta a ponta, pela API e com a API-Football desligada (sem chave): uma rodada inteira
 * só com lançamento manual, e o reprocessamento. Rodada 1: Alfa x Beta e Gama x Delta, as duas com ID na
 * API-Football (o caso difícil: sem ação do ADMIN, o ciclo esperaria a API). Rodada 2: Beta x Alfa.
 */
@SpringBootTest(properties = "app.api-football.chave=")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiFootballFalso.Config.class, PainelAdminTests.Config.class})
@ActiveProfiles("test")
@WithMockUser(username = "chefe", roles = "ADMIN")
class PainelAdminTests {

    private static final Instant INICIO = Instant.parse("2027-01-25T12:00:00Z");
    private static final Instant JOGO_1 = Instant.parse("2027-01-27T21:30:00Z");
    private static final Instant JOGO_2 = Instant.parse("2027-02-03T21:30:00Z");
    private static final BigDecimal PRECO = new BigDecimal("5.00");

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @Primary
        RelogioControlado relogioControlado() {
            return new RelogioControlado();
        }

        /**
         * Valorização simples (preço + pontos ÷ 10), só de quem jogou: quem deixa de ter jogado num
         * reprocessamento precisa voltar ao preço da consolidada sem ajuda dela. Por último, para os números do
         * teste não dependerem de outra implementação.
         */
        @Bean
        @Order
        ValorizacaoPrecos valorizacaoDeTeste(JdbcTemplate jdbc) {
            return (consolidada, proxima) -> jdbc.update("""
                    UPDATE atleta_rodada p SET preco = c.preco + ROUND(c.pontos / 10, 2),
                                               variacao = ROUND(c.pontos / 10, 2)
                    FROM atleta_rodada c JOIN pontuacao_atleta_rodada pt
                         ON pt.rodada_id = c.rodada_id AND pt.atleta_id = c.atleta_id AND pt.jogou
                    WHERE c.rodada_id = ? AND p.rodada_id = ? AND p.atleta_id = c.atleta_id
                    """, consolidada.getId(), proxima.getId());
        }
    }

    static class RelogioControlado extends Clock {

        private volatile Instant agora = INICIO;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RelogioControlado relogio;

    @Autowired
    private ApiFootballFalso api;

    @Autowired
    private GravacaoCatalogo gravacao;

    @Autowired
    private LockProvider travas;

    private long r1;
    private long r2;
    private long alfa;
    private long beta;
    private long alfaBeta;
    private long gamaDelta;
    /** Atacante, zagueiro, goleiro e técnico do Alfa; meia do Beta; atacante do Gama (jogo adiado). */
    private long atacante;
    private long zagueiro;
    private long goleiro;
    private long tecnico;
    private long meia;
    private long atacanteGama;
    private long time;

    @BeforeEach
    void cenario() {
        limpar();
        relogio.agora = INICIO;
        long temporada = id("SELECT id FROM temporada WHERE atual");
        r1 = id("INSERT INTO rodada (temporada_id, numero) VALUES (?, 1) RETURNING id", temporada);
        r2 = id("INSERT INTO rodada (temporada_id, numero) VALUES (?, 2) RETURNING id", temporada);
        alfa = clube("Alfa", "ALF", "c1");
        beta = clube("Beta", "BET", "c2");
        long gama = clube("Gama", "GAM", "c3");
        long delta = clube("Delta", "DEL", "c4");
        alfaBeta = partida(r1, alfa, beta, JOGO_1, "p1");
        gamaDelta = partida(r1, gama, delta, JOGO_1, "p2");
        partida(r2, beta, alfa, JOGO_2, "p3");
        goleiro = atleta("Goleiro", "GOL", alfa);
        zagueiro = atleta("Zagueiro", "ZAG", alfa);
        atacante = atleta("Atacante", "ATA", alfa);
        tecnico = atleta("Técnico", "TEC", alfa);
        meia = atleta("Meia", "MEI", beta);
        atacanteGama = atleta("Atacante Gama", "ATA", gama);
        jdbc.update("INSERT INTO atleta_rodada (atleta_id, rodada_id, preco) SELECT id, ?, ? FROM atleta", r1, PRECO);

        long usuario = id("INSERT INTO usuario (login, nome, papel, ativo, criado_em) "
                + "VALUES ('painel.ana', 'Ana', 'USER', TRUE, now()) RETURNING id");
        time = id("INSERT INTO time (usuario_id, nome, criado_em) VALUES (?, 'Time da Ana', now()) RETURNING id",
                usuario);
        escalar(r1, PRECO);
    }

    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE time_rodada, escalacao_atleta, escalacao, time, atleta_rodada, partida, atleta, rodada,"
                + " clube, mapeamento_externo, api_resposta, api_cota, auditoria_admin CASCADE");
        jdbc.update("DELETE FROM usuario WHERE login LIKE 'painel.%'");
        api.limpar();
    }

    @Test
    void rodadaInteiraSoComLancamentoManualEAApiDesligada() throws Exception {
        relogio.agora = JOGO_1;
        ciclo("/ciclo/avancar?apurar=false").andExpect(jsonPath("$.status").value("EM_APURACAO"));

        // Horas depois, a API não respondeu nada: as duas partidas travam a consolidação.
        relogio.agora = JOGO_1.plusSeconds(5 * 3600);
        ciclo("/ciclo/avancar").andExpect(jsonPath("$.status").value("EM_APURACAO"))
                .andExpect(jsonPath("$.pendencias.length()").value(2));

        // A grade traz os jogadores dos dois times, sem o técnico.
        mvc.perform(get("/api/admin/partidas/{id}", alfaBeta)).andExpect(status().isOk())
                .andExpect(jsonPath("$.casa.nome").value("Alfa"))
                .andExpect(jsonPath("$.situacao").value("NAO_ENCERRADA"))
                .andExpect(jsonPath("$.naApi").value(true))
                .andExpect(jsonPath("$.atletas.length()").value(4))
                .andExpect(jsonPath("$.atletas[?(@.posicao == 'TEC')]").isEmpty());

        // Sem scouts, não dá para dar como pronta.
        mvc.perform(put("/api/admin/partidas/{id}/pronta", alfaBeta).with(csrf())).andExpect(status().isConflict());
        lancarScouts(1, 90).andExpect(status().isOk())
                .andExpect(jsonPath("$.atletas[?(@.apelido == 'Atacante')].scouts.G").value(1))
                .andExpect(jsonPath("$.atletas[?(@.apelido == 'Atacante')].participacaoManual").value(true));
        resultado(alfaBeta, "{\"status\": \"ENCERRADA\", \"placarCasa\": 1, \"placarVisitante\": 0}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultadoManual").value(true))
                .andExpect(jsonPath("$.situacao").value("AGUARDANDO_SCOUTS"));
        ciclo("/ciclo/avancar").andExpect(jsonPath("$.status").value("EM_APURACAO"));
        mvc.perform(put("/api/admin/partidas/{id}/pronta", alfaBeta).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("PRONTA"))
                .andExpect(jsonPath("$.scoutsManuais").value(true));
        resultado(gamaDelta, "{\"status\": \"ADIADA\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("FORA_DA_JANELA"));
        mvc.perform(get("/api/admin/rodadas/ciclo")).andExpect(jsonPath("$.pendencias.length()").value(0))
                .andExpect(jsonPath("$.podeReprocessar").value(true))
                .andExpect(jsonPath("$.detalhes[?(@.id == " + alfaBeta + ")].scoutsManuais").value(true));

        // Da apuração à consolidação e à abertura da rodada 2, sem mais nada do ADMIN.
        ciclo("/ciclo/avancar").andExpect(jsonPath("$.status").value("ABERTO"))
                .andExpect(jsonPath("$.rodada").value(2));
        assertThat(statusDa(r1)).isEqualTo("CONSOLIDADA");
        assertThat(api.total()).isZero();

        // Atacante G (8) + CA (−1); goleiro SG (5); técnico (7 + 5 + 5) ÷ 11 + vitória.
        assertThat(pontos(atacante)).isEqualByComparingTo("7.00");
        assertThat(pontos(goleiro)).isEqualByComparingTo("5.00");
        assertThat(pontos(tecnico)).isEqualByComparingTo("2.55");
        // Quem não entrou em campo e quem teve o jogo adiado: 0.
        assertThat(pontos(meia)).isEqualByComparingTo("0");
        assertThat(pontos(atacanteGama)).isEqualByComparingTo("0");
        // Time: atacante é o capitão (×1,5).
        assertThat(pontosDoTime()).isEqualByComparingTo("10.50");
        assertThat(preco(r2, atacante)).isEqualByComparingTo("5.70");
        assertThat(contar("escalacao WHERE copiada AND rodada_id = " + r2)).isEqualTo(1);

        // Tudo auditado, com quem fez.
        assertThat(contar("auditoria_admin WHERE usuario = 'chefe' AND resultado = 'SUCESSO'")).isEqualTo(8);
        assertThat(contar("auditoria_admin WHERE resultado = 'FALHA' AND status_http = 409")).isEqualTo(1);
    }

    @Test
    void sincronizacaoNaoDesfazOResultadoManualAteODevolver() throws Exception {
        resultado(gamaDelta, "{\"status\": \"ADIADA\"}").andExpect(status().isOk());
        resultado(alfaBeta, "{\"status\": \"ENCERRADA\", \"placarCasa\": 2, \"placarVisitante\": 1}")
                .andExpect(status().isOk());

        sincronizar(0);

        assertThat(jdbc.queryForObject("SELECT status FROM partida WHERE id = ?", String.class, gamaDelta))
                .isEqualTo("ADIADA");
        assertThat(placar(alfaBeta)).isEqualTo("ENCERRADA 2 x 1");

        // Devolvida ao automático, a próxima sincronização volta a mandar.
        mvc.perform(delete("/api/admin/partidas/{id}/resultado", alfaBeta).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.resultadoManual").value(false))
                .andExpect(jsonPath("$.placarCasa").value(2));
        sincronizar(3);
        assertThat(placar(alfaBeta)).isEqualTo("ENCERRADA 3 x 0");
    }

    @Test
    void reprocessarAUltimaConsolidadaRefazPontosPrecosSuspensoesETimes() throws Exception {
        consolidarRodada1();
        // A Ana já salvou a escalação da rodada 2 (a cópia), com os preços de antes da correção.
        assertThat(compra(r2, atacante)).isEqualByComparingTo("5.70");
        assertThat(patrimonio(r1)).isEqualByComparingTo("100.70");

        // Correção: o gol foi do zagueiro; o atacante nem jogou, e o zagueiro foi expulso.
        mvc.perform(put("/api/admin/partidas/{id}/scouts", alfaBeta).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"atletas": [
                          {"atletaId": %d, "entrouEmCampo": false, "minutos": 0, "scouts": {"G": 0, "CA": 0}},
                          {"atletaId": %d, "scouts": {"G": 1, "CV": 1}}]}
                        """.formatted(atacante, zagueiro))).andExpect(status().isOk());
        for (int vez = 1; vez <= 2; vez++) { // idempotente
            ciclo("/1/reprocessamento").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONSOLIDADA"));

            assertThat(statusDa(r1)).isEqualTo("CONSOLIDADA");
            assertThat(pontos(atacante)).isEqualByComparingTo("0");
            assertThat(pontos(zagueiro)).isEqualByComparingTo("10.00");
            assertThat(pontosDoTime()).isEqualByComparingTo("0");
            // O atacante volta ao preço da rodada 1, sem média; o zagueiro valoriza.
            Map<String, Object> linha = jdbc.queryForMap(
                    "SELECT * FROM atleta_rodada WHERE rodada_id = ? AND atleta_id = ?", r2, atacante);
            assertThat((BigDecimal) linha.get("preco")).isEqualByComparingTo("5.00");
            assertThat((BigDecimal) linha.get("variacao")).isEqualByComparingTo("0");
            assertThat((BigDecimal) linha.get("media")).isEqualByComparingTo("0");
            assertThat(linha.get("jogos")).isEqualTo(0);
            assertThat(preco(r2, zagueiro)).isEqualByComparingTo("6.00");
            // Escalação já salva na rodada 2: preço de compra novo, e o patrimônio bate com ele.
            assertThat(compra(r2, atacante)).isEqualByComparingTo("5.00");
            assertThat(patrimonio(r1)).isEqualByComparingTo("100.00");
            // A escalação da própria rodada 1 não muda.
            assertThat(compra(r1, atacante)).isEqualByComparingTo("5.00");
            // Suspensão pelo vermelho corrigido, já no mercado aberto.
            assertThat(contar("suspensao_atleta WHERE rodada_id = " + r2)).isEqualTo(1);
            assertThat(statusDoAtleta(zagueiro)).isEqualTo("SUSPENSO AUTOMATICO");
            assertThat(contar("pontuacao_atleta_rodada WHERE parcial")).isZero();
        }

        // O vermelho era engano: a suspensão some. O status manual do ADMIN nesta rodada fica.
        mvc.perform(put("/api/admin/mercado/atletas/{id}/status", goleiro).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"DUVIDA\"}"));
        mvc.perform(put("/api/admin/partidas/{id}/scouts", alfaBeta).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(
                        "{\"atletas\": [{\"atletaId\": %d, \"scouts\": {\"CV\": 0}}]}".formatted(zagueiro)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/admin/partidas/{id}/reprocessamento", alfaBeta).with(csrf()))
                .andExpect(status().isOk());
        assertThat(contar("suspensao_atleta WHERE rodada_id = " + r2)).isZero();
        assertThat(statusDoAtleta(zagueiro)).isEqualTo("PROVAVEL AUTOMATICO");
        assertThat(statusDoAtleta(goleiro)).isEqualTo("DUVIDA MANUAL");
        assertThat(pontos(zagueiro)).isEqualByComparingTo("13.00");
    }

    @Test
    void soReprocessaAUltimaConsolidadaComOMercadoDaSeguinteAberto() throws Exception {
        // Rodada 1 ainda aberta: nada a reprocessar.
        ciclo("/1/reprocessamento").andExpect(status().isConflict());
        consolidarRodada1();
        ciclo("/2/reprocessamento").andExpect(status().isConflict());
        ciclo("/1/reprocessamento").andExpect(status().isOk());

        // Outra execução do ciclo segura a trava: 409.
        var trava = travas.lock(new LockConfiguration(Instant.now(), CicloRodadaService.TRAVA,
                java.time.Duration.ofMinutes(1), java.time.Duration.ZERO)).orElseThrow();
        ciclo("/1/reprocessamento").andExpect(status().isConflict());
        trava.unlock();

        // Passou do fechamento da rodada 2, mesmo antes de o job fechá-la: não dá mais, nem para corrigir scouts.
        relogio.agora = JOGO_2;
        ciclo("/1/reprocessamento").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("não está mais aberto")));
        lancarScouts(2, 90).andExpect(status().isConflict());
        resultado(alfaBeta, "{\"status\": \"ADIADA\"}").andExpect(status().isConflict());
        mvc.perform(get("/api/admin/rodadas/1/ciclo")).andExpect(jsonPath("$.podeReprocessar").value(false));
    }

    @Test
    void emApuracaoReprocessarEApurarDeNovo() throws Exception {
        relogio.agora = JOGO_1;
        ciclo("/ciclo/avancar?apurar=false");
        lancarScouts(1, 90);
        resultado(alfaBeta, "{\"status\": \"ENCERRADA\", \"placarCasa\": 1, \"placarVisitante\": 0}");
        mvc.perform(put("/api/admin/partidas/{id}/pronta", alfaBeta).with(csrf()));

        ciclo("/1/reprocessamento").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EM_APURACAO"));
        assertThat(jdbc.queryForObject("SELECT pontos FROM pontuacao_atleta_rodada WHERE atleta_id = ? AND parcial",
                BigDecimal.class, atacante)).isEqualByComparingTo("7.00");

        // Devolvida à API: volta a esperar os scouts dela.
        mvc.perform(delete("/api/admin/partidas/{id}/pronta", alfaBeta).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("AGUARDANDO_SCOUTS"));
    }

    @Test
    void validaResultadoEScouts() throws Exception {
        resultado(alfaBeta, "{\"status\": \"ENCERRADA\"}").andExpect(status().isBadRequest());
        resultado(alfaBeta, "{\"status\": \"EM_ANDAMENTO\", \"placarCasa\": 1}").andExpect(status().isBadRequest());
        resultado(alfaBeta, "{\"status\": \"ENCERRADA\", \"placarCasa\": -1, \"placarVisitante\": 0}")
                .andExpect(status().isBadRequest());
        resultado(999_999, "{\"status\": \"ADIADA\"}").andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/partidas/999999")).andExpect(status().isNotFound());

        // Tudo ou nada: a segunda linha é inválida, a primeira não fica gravada.
        for (String segunda : List.of(
                "{\"atletaId\": " + atacanteGama + ", \"scouts\": {\"G\": 1}}",
                "{\"atletaId\": " + tecnico + ", \"scouts\": {\"V\": 1}}",
                "{\"atletaId\": " + zagueiro + ", \"scouts\": {\"XX\": 1}}",
                "{\"atletaId\": " + zagueiro + ", \"scouts\": {\"G\": 100}}")) {
            mvc.perform(put("/api/admin/partidas/{id}/scouts", alfaBeta).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(
                            "{\"atletas\": [{\"atletaId\": %d, \"scouts\": {\"G\": 1}}, %s]}"
                                    .formatted(atacante, segunda))).andExpect(status().isBadRequest());
        }
        assertThat(contar("participacao_partida")).isZero();
    }

    @Test
    void listaAtletasPorStatusEOrigem() throws Exception {
        mvc.perform(put("/api/admin/mercado/atletas/{id}/status", atacante).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"DUVIDA\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/mercado/atletas")).andExpect(jsonPath("$.page.totalElements").value(6));
        mvc.perform(get("/api/admin/mercado/atletas").param("origem", "MANUAL"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].apelido").value("Atacante"))
                .andExpect(jsonPath("$.content[0].clube.abreviacao").value("ALF"))
                .andExpect(jsonPath("$.content[0].statusOrigem").value("MANUAL"));
        mvc.perform(get("/api/admin/mercado/atletas").param("clube", String.valueOf(alfa)).param("posicao", "gol")
                .param("status", "PROVAVEL").param("busca", "GOLEI"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(goleiro));
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/admin/partidas/1", "PUT,/api/admin/partidas/1/resultado",
            "DELETE,/api/admin/partidas/1/resultado", "PUT,/api/admin/partidas/1/scouts",
            "PUT,/api/admin/partidas/1/pronta", "DELETE,/api/admin/partidas/1/pronta",
            "POST,/api/admin/partidas/1/reprocessamento", "POST,/api/admin/rodadas/1/reprocessamento",
            "GET,/api/admin/mercado/atletas", "GET,/api/admin/auditoria"})
    @WithMockUser
    void usuarioComumRecebe403EmTodaRotaNova(String metodo, String rota) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(metodo), rota).with(csrf())).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------------------------------------------------

    private void consolidarRodada1() throws Exception {
        relogio.agora = JOGO_1;
        ciclo("/ciclo/avancar?apurar=false");
        lancarScouts(1, 90).andExpect(status().isOk());
        resultado(alfaBeta, "{\"status\": \"ENCERRADA\", \"placarCasa\": 1, \"placarVisitante\": 0}");
        mvc.perform(put("/api/admin/partidas/{id}/pronta", alfaBeta).with(csrf()));
        resultado(gamaDelta, "{\"status\": \"ADIADA\"}");
        ciclo("/ciclo/avancar").andExpect(jsonPath("$.rodada").value(2)).andExpect(jsonPath("$.status").value("ABERTO"));
    }

    /** Alfa: atacante com gols e um amarelo, goleiro e zagueiro com SG. Beta: o meia ficou no banco. */
    private ResultActions lancarScouts(int gols, int minutos) throws Exception {
        return mvc.perform(put("/api/admin/partidas/{id}/scouts", alfaBeta).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"atletas": [
                          {"atletaId": %d, "entrouEmCampo": true, "minutos": %d, "scouts": {"G": %d, "CA": 1}},
                          {"atletaId": %d, "entrouEmCampo": true, "minutos": 90, "scouts": {"SG": 1}},
                          {"atletaId": %d, "entrouEmCampo": true, "minutos": 90, "scouts": {"SG": 1}},
                          {"atletaId": %d, "entrouEmCampo": false}]}
                        """.formatted(atacante, minutos, gols, goleiro, zagueiro, meia)));
    }

    private ResultActions resultado(long partida, String corpo) throws Exception {
        return mvc.perform(put("/api/admin/partidas/{id}/resultado", partida).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions ciclo(String caminho) throws Exception {
        return mvc.perform(post("/api/admin/rodadas" + caminho).with(csrf()));
    }

    /** A tabela como a API a mostraria: as duas partidas da rodada 1 encerradas com {@code golsCasa} x 0. */
    private void sincronizar(int golsCasa) {
        OffsetDateTime data = JOGO_1.atOffset(ZoneOffset.UTC);
        gravacao.gravarPartidas(Provedor.API_FOOTBALL, 2027, List.of(
                new PartidaExterna("p1", 1, externo("c1"), externo("c2"), data, StatusPartida.ENCERRADA, golsCasa, 0),
                new PartidaExterna("p2", 1, externo("c3"), externo("c4"), data, StatusPartida.ENCERRADA, golsCasa, 0)));
    }

    private static ClubeExterno externo(String id) {
        return new ClubeExterno(id, id, id, null);
    }

    private void escalar(long rodada, BigDecimal preco) {
        long escalacao = id("INSERT INTO escalacao (time_id, rodada_id, esquema_id, capitao_id, atualizada_em) "
                + "VALUES (?, ?, 3, ?, now()) RETURNING id", time, rodada, atacante);
        for (long atleta : List.of(atacante, meia)) {
            jdbc.update("INSERT INTO escalacao_atleta (escalacao_id, atleta_id, preco_compra) VALUES (?, ?, ?)",
                    escalacao, atleta, preco);
        }
    }

    private long clube(String nome, String abreviacao, String externo) {
        long id = id("INSERT INTO clube (nome, abreviacao) VALUES (?, ?) RETURNING id", nome, abreviacao);
        mapear("CLUBE", id, externo);
        return id;
    }

    private long partida(long rodada, long casa, long visitante, Instant quando, String externo) {
        long id = id("INSERT INTO partida (rodada_id, clube_casa_id, clube_visitante_id, data_hora) "
                + "VALUES (?, ?, ?, ?) RETURNING id", rodada, casa, visitante, quando.atOffset(ZoneOffset.UTC));
        mapear("PARTIDA", id, externo);
        return id;
    }

    private long atleta(String nome, String posicao, long clube) {
        return id("INSERT INTO atleta (nome, apelido, posicao_id, clube_id) VALUES (?, ?, "
                + "(SELECT id FROM posicao WHERE codigo = ?), ?) RETURNING id", nome, nome, posicao, clube);
    }

    private void mapear(String entidade, long id, String externo) {
        jdbc.update("INSERT INTO mapeamento_externo (entidade, id_interno, provedor, id_externo) "
                + "VALUES (?, ?, 'API_FOOTBALL', ?)", entidade, id, externo);
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private int contar(String tabelaECondicao) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM " + tabelaECondicao, Integer.class);
        return n == null ? 0 : n;
    }

    private String statusDa(long rodada) {
        return jdbc.queryForObject("SELECT status FROM rodada WHERE id = ?", String.class, rodada);
    }

    private String statusDoAtleta(long atleta) {
        return jdbc.queryForObject("SELECT status || ' ' || status_origem FROM atleta WHERE id = ?", String.class,
                atleta);
    }

    private String placar(long partida) {
        return jdbc.queryForObject("SELECT status || ' ' || placar_casa || ' x ' || placar_visitante FROM partida "
                + "WHERE id = ?", String.class, partida);
    }

    private BigDecimal pontos(long atleta) {
        return jdbc.queryForObject("SELECT pontos FROM atleta_rodada WHERE rodada_id = ? AND atleta_id = ?",
                BigDecimal.class, r1, atleta);
    }

    private BigDecimal preco(long rodada, long atleta) {
        return jdbc.queryForObject("SELECT preco FROM atleta_rodada WHERE rodada_id = ? AND atleta_id = ?",
                BigDecimal.class, rodada, atleta);
    }

    private BigDecimal compra(long rodada, long atleta) {
        return jdbc.queryForObject("SELECT ea.preco_compra FROM escalacao_atleta ea JOIN escalacao e "
                + "ON e.id = ea.escalacao_id WHERE e.rodada_id = ? AND ea.atleta_id = ?", BigDecimal.class, rodada,
                atleta);
    }

    private BigDecimal pontosDoTime() {
        return jdbc.queryForObject("SELECT pontos FROM time_rodada WHERE time_id = ? AND rodada_id = ?",
                BigDecimal.class, time, r1);
    }

    private BigDecimal patrimonio(long rodada) {
        return jdbc.queryForObject("SELECT patrimonio FROM time_rodada WHERE time_id = ? AND rodada_id = ?",
                BigDecimal.class, time, rodada);
    }
}
