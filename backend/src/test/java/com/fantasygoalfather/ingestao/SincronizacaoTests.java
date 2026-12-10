package com.fantasygoalfather.ingestao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.ingestao.ApiFootballHttp.Resposta;
import com.fantasygoalfather.ingestao.SincronizacaoService.Resumo;
import com.fantasygoalfather.ingestao.SincronizacaoService.Situacao;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Sincronização com a API-Football contra um Postgres real, com o transporte HTTP trocado pelas fixtures
 * JSON do spike ({@link ApiFootballFalso}): nenhum teste chama a API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiFootballFalso.Config.class})
@ActiveProfiles("test")
class SincronizacaoTests {

    private static final Map<String, String> LIGA_2024 = Map.of("league", "71", "season", "2024");
    /** 1 /teams + 1 /fixtures + 20 /players/squads. */
    private static final int REQUISICOES_INICIAIS = 22;

    @Autowired
    private SincronizacaoService sincronizacao;

    @Autowired
    private QuotaGuard quota;

    @Autowired
    private ApiFootballFalso api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void limpar() {
        jdbc.execute("TRUNCATE partida, atleta, rodada, clube, mapeamento_externo, api_resposta, api_cota CASCADE");
        jdbc.update("DELETE FROM temporada WHERE ano = 2024");
        api.limpar();
    }

    @Test
    void sincronizaClubesTabelaEElencos() {
        Resumo resumo = sincronizacao.sincronizar();

        assertThat(resumo.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(resumo.clubes()).isEqualTo(20);
        assertThat(resumo.partidas()).isEqualTo(10);
        assertThat(resumo.atletas()).isEqualTo(8);
        assertThat(resumo.requisicoes()).isEqualTo(REQUISICOES_INICIAIS);
        assertThat(contar("clube")).isEqualTo(20);
        assertThat(contar("partida")).isEqualTo(10);
        assertThat(contar("atleta")).isEqualTo(8);

        // A temporada 2024 é criada (sem virar a atual) e a tabela inteira vem de UMA chamada.
        assertThat(jdbc.queryForObject("SELECT atual FROM temporada WHERE ano = 2024", Boolean.class)).isFalse();
        assertThat(api.chamadas("fixtures", LIGA_2024)).isEqualTo(1);

        Map<String, Object> partida = partida("1180355");
        assertThat(partida).containsEntry("rodada", 1).containsEntry("casa", "Internacional")
                .containsEntry("visitante", "Bahia").containsEntry("placar_casa", 2)
                .containsEntry("placar_visitante", 1).containsEntry("status", "ENCERRADA");
        assertThat(dataHora(partida)).isEqualTo(OffsetDateTime.parse("2024-04-13T21:30:00Z"));

        assertThat(jdbc.queryForObject("SELECT abreviacao FROM clube WHERE nome = 'Internacional'", String.class))
                .isEqualTo("INT");
        // Sem "code" na API: abreviação derivada do nome.
        assertThat(jdbc.queryForObject("SELECT abreviacao FROM clube WHERE nome = 'Cuiaba'", String.class))
                .isEqualTo("CUI");

        // Posição provisória: Defender vira ZAG (LAT x ZAG vem do Cartola/ADMIN).
        assertThat(atleta("10137")).containsEntry("posicao", "ZAG").containsEntry("clube", "Internacional");
        assertThat(atleta("2501")).containsEntry("posicao", "GOL");
        assertThat(atleta("9512")).containsEntry("posicao", "MEI");
        assertThat(atleta("2283")).containsEntry("posicao", "ATA");
        assertThat(contar("api_resposta")).isEqualTo(REQUISICOES_INICIAIS);
    }

    @Test
    void rodarDuasVezesNaoDuplicaNemRepeteChamadas() {
        sincronizacao.sincronizar();
        Resumo segunda = sincronizacao.sincronizar();

        assertThat(segunda.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(segunda.requisicoes()).isZero();
        assertThat(api.total()).isEqualTo(REQUISICOES_INICIAIS);
        assertThat(contar("clube")).isEqualTo(20);
        assertThat(contar("partida")).isEqualTo(10);
        assertThat(contar("atleta")).isEqualTo(8);
        assertThat(contar("rodada")).isEqualTo(1);
        assertThat(contar("mapeamento_externo")).isEqualTo(20 + 10 + 8);
        assertThat(quota.consumoHoje()).isEqualTo(REQUISICOES_INICIAIS);
    }

    @Test
    void partidaRemarcadaAtualizaDataERodada() throws Exception {
        sincronizacao.sincronizar();
        Long id = (Long) partida("1180355").get("id");

        ObjectNode tabela = (ObjectNode) json.readTree(ApiFootballFalso.fixture("fixtures_71_2024.json"));
        for (JsonNode item : (ArrayNode) tabela.path("response")) {
            if (item.path("fixture").path("id").asLong() == 1180355) {
                ObjectNode fixture = (ObjectNode) item.path("fixture");
                fixture.put("date", "2024-05-01T22:00:00+00:00");
                ((ObjectNode) fixture.path("status")).put("short", "NS");
                ((ObjectNode) item.path("league")).put("round", "Regular Season - 2");
                ((ObjectNode) item.path("goals")).putNull("home").putNull("away");
            }
        }
        api.responder("fixtures", LIGA_2024, json.writeValueAsString(tabela));
        vencerCache("fixtures");

        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(Situacao.CONCLUIDA);

        Map<String, Object> remarcada = partida("1180355");
        assertThat(remarcada).containsEntry("id", id).containsEntry("rodada", 2).containsEntry("status", "AGENDADA")
                .containsEntry("placar_casa", null).containsEntry("placar_visitante", null);
        assertThat(dataHora(remarcada)).isEqualTo(OffsetDateTime.parse("2024-05-01T22:00:00Z"));
        assertThat(contar("partida")).isEqualTo(10);
        assertThat(contar("rodada")).isEqualTo(2);
        // Só a tabela vencida foi buscada de novo.
        assertThat(api.chamadas("fixtures", LIGA_2024)).isEqualTo(2);
        assertThat(api.total()).isEqualTo(REQUISICOES_INICIAIS + 1);
    }

    @Test
    void atletaTransferidoMudaDeClubeSemPerderOHistorico() throws Exception {
        sincronizacao.sincronizar();
        Map<String, Object> antes = atleta("10314");
        assertThat(antes).containsEntry("clube", "Bahia");

        // Everaldo vai do Bahia para o Internacional; Gabriel Xavier sai do Bahia e não vai para outro clube.
        ObjectNode bahia = (ObjectNode) json.readTree(ApiFootballFalso.fixture("squads_118.json"));
        ArrayNode jogadoresBahia = (ArrayNode) bahia.path("response").get(0).path("players");
        JsonNode everaldo = null;
        for (int i = jogadoresBahia.size() - 1; i >= 0; i--) {
            String id = jogadoresBahia.get(i).path("id").asText();
            if (id.equals("10314")) {
                everaldo = jogadoresBahia.remove(i);
            } else if (id.equals("10088")) {
                jogadoresBahia.remove(i);
            }
        }
        ObjectNode inter = (ObjectNode) json.readTree(ApiFootballFalso.fixture("squads_119.json"));
        ((ArrayNode) inter.path("response").get(0).path("players")).add(everaldo);
        api.responder("players/squads", Map.of("team", "118"), json.writeValueAsString(bahia));
        api.responder("players/squads", Map.of("team", "119"), json.writeValueAsString(inter));
        vencerCache("players/squads");

        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(Situacao.CONCLUIDA);

        Map<String, Object> depois = atleta("10314");
        assertThat(depois.get("id")).isEqualTo(antes.get("id"));
        assertThat(depois).containsEntry("clube", "Internacional");
        assertThat(atleta("10088")).containsEntry("clube", null);
        assertThat(contar("atleta")).isEqualTo(8);
        assertThat(contar("mapeamento_externo WHERE entidade = 'ATLETA'")).isEqualTo(8);
    }

    @Test
    void elencoVazioNoProvedorNaoTiraOsAtletasDoClube() throws Exception {
        sincronizacao.sincronizar();
        assertThat(atleta("10314")).containsEntry("clube", "Bahia");

        ObjectNode bahia = (ObjectNode) json.readTree(ApiFootballFalso.fixture("squads_118.json"));
        bahia.putArray("response");
        bahia.put("results", 0);
        api.responder("players/squads", Map.of("team", "118"), json.writeValueAsString(bahia));
        vencerCache("players/squads");

        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(Situacao.CONCLUIDA);

        assertThat(atleta("10314")).containsEntry("clube", "Bahia");
        assertThat(atleta("10088")).containsEntry("clube", "Bahia");
    }

    @Test
    void naReservaDaCotaOJobAdiaSemFalharEContinuaNoDiaSeguinte() {
        // Faltam 2 requisições para a reserva (100 - 20): dá para clubes e tabela, não para os elencos.
        jdbc.update("INSERT INTO api_cota (dia, requisicoes) VALUES (?, ?)", LocalDate.now(ZoneOffset.UTC),
                quota.limiteDiario() - quota.reserva() - 2);

        Resumo adiada = sincronizacao.sincronizar();

        assertThat(adiada.situacao()).isEqualTo(Situacao.ADIADA);
        assertThat(adiada.mensagem()).contains("Cota");
        assertThat(api.total()).isEqualTo(2);
        assertThat(quota.consumoHoje()).isEqualTo(quota.limiteDiario() - quota.reserva());
        assertThat(quota.podeChamar(QuotaGuard.Prioridade.SINCRONIZACAO)).isFalse();
        assertThat(quota.podeChamar(QuotaGuard.Prioridade.CONSOLIDACAO)).isTrue();
        assertThat(contar("clube")).isEqualTo(20);
        assertThat(contar("partida")).isEqualTo(10);
        assertThat(contar("atleta")).isZero();

        // Dia seguinte (cota zerada): só os elencos são buscados; clubes e tabela vêm do cache.
        jdbc.update("DELETE FROM api_cota");
        Resumo seguinte = sincronizacao.sincronizar();

        assertThat(seguinte.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(seguinte.requisicoes()).isEqualTo(20);
        assertThat(api.total()).isEqualTo(REQUISICOES_INICIAIS);
        assertThat(contar("atleta")).isEqualTo(8);
    }

    @Test
    void respostaComErroNaoVaiParaOCache() {
        api.roteirizar("teams", LIGA_2024, new Resposta(200,
                "{\"get\":\"teams\",\"errors\":{\"token\":\"Error/Missing application key\"},\"response\":[]}", null));

        Resumo falha = sincronizacao.sincronizar();

        assertThat(falha.situacao()).isEqualTo(Situacao.FALHOU);
        assertThat(falha.mensagem()).contains("token");
        assertThat(contar("api_resposta")).isZero();

        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(api.chamadas("teams", LIGA_2024)).isEqualTo(2);
    }

    @Test
    void limitePorMinutoEsperaETentaDeNovo() {
        api.roteirizar("teams", LIGA_2024, new Resposta(429, "", null));

        Resumo resumo = sincronizacao.sincronizar();

        assertThat(resumo.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(api.chamadas("teams", LIGA_2024)).isEqualTo(2);
        // A tentativa com 429 também conta na cota.
        assertThat(resumo.requisicoes()).isEqualTo(REQUISICOES_INICIAIS + 1);
    }

    @Test
    void limitePorMinutoPersistenteAdia() {
        api.roteirizar("teams", LIGA_2024,
                new Resposta(429, "", null), new Resposta(429, "", null), new Resposta(429, "", null));

        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(Situacao.ADIADA);
        assertThat(contar("api_resposta")).isZero();
    }

    @Test
    void cotaInformadaPelaApiAtualizaOContador() {
        api.roteirizar("teams", LIGA_2024, new Resposta(200, ApiFootballFalso.fixture("teams_71_2024.json"), 70));

        sincronizacao.sincronizar();

        // A API disse que restavam 70 (30 usadas, inclusive fora do app): o contador acompanha.
        assertThat(quota.consumoHoje()).isEqualTo(30 + REQUISICOES_INICIAIS - 1);
    }

    @Test
    void cotaDoDiaEsgotadaNaApiAdia() {
        api.roteirizar("teams", LIGA_2024, new Resposta(200,
                "{\"errors\":{\"requests\":\"You have reached the request limit for the day\"},\"response\":[]}",
                null));

        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(Situacao.ADIADA);
        assertThat(quota.consumoHoje()).isEqualTo(quota.limiteDiario());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDisparaASincronizacaoSobDemanda() throws Exception {
        Optional<Resumo> anterior = sincronizacao.ultimo();

        mvc.perform(post("/api/admin/sincronizacao").with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.cota.limiteDiario").value(100))
                .andExpect(jsonPath("$.cota.reserva").value(20));

        long limite = System.currentTimeMillis() + 30_000;
        while (sincronizacao.ultimo().equals(anterior) && System.currentTimeMillis() < limite) {
            Thread.sleep(50);
        }
        while (sincronizacao.emAndamento() && System.currentTimeMillis() < limite) {
            Thread.sleep(50);
        }

        mvc.perform(get("/api/admin/sincronizacao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emAndamento").value(false))
                .andExpect(jsonPath("$.ultima.situacao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.ultima.temporada").value(2024))
                .andExpect(jsonPath("$.ultima.partidas").value(10))
                .andExpect(jsonPath("$.cota.consumoHoje").value(REQUISICOES_INICIAIS));
    }

    @Test
    @WithMockUser
    void sincronizacaoSoParaAdmin() throws Exception {
        mvc.perform(post("/api/admin/sincronizacao").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/sincronizacao")).andExpect(status().isForbidden());
        assertThat(api.total()).isZero();
    }

    private int contar(String tabela) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabela, Integer.class);
    }

    private void vencerCache(String endpoint) {
        jdbc.update("UPDATE api_resposta SET buscado_em = buscado_em - INTERVAL '8 days' WHERE endpoint = ?",
                endpoint);
    }

    private Map<String, Object> partida(String idExterno) {
        return jdbc.queryForMap("""
                SELECT p.id, r.numero AS rodada, c.nome AS casa, v.nome AS visitante, p.placar_casa,
                       p.placar_visitante, p.status, p.data_hora
                FROM partida p
                JOIN mapeamento_externo m ON m.entidade = 'PARTIDA' AND m.provedor = 'API_FOOTBALL'
                     AND m.id_interno = p.id
                JOIN rodada r ON r.id = p.rodada_id
                JOIN clube c ON c.id = p.clube_casa_id
                JOIN clube v ON v.id = p.clube_visitante_id
                WHERE m.id_externo = ?
                """, idExterno);
    }

    private Map<String, Object> atleta(String idExterno) {
        return jdbc.queryForMap("""
                SELECT a.id, a.nome, po.codigo AS posicao, c.nome AS clube
                FROM atleta a
                JOIN mapeamento_externo m ON m.entidade = 'ATLETA' AND m.provedor = 'API_FOOTBALL'
                     AND m.id_interno = a.id
                JOIN posicao po ON po.id = a.posicao_id
                LEFT JOIN clube c ON c.id = a.clube_id
                WHERE m.id_externo = ?
                """, idExterno);
    }

    private static OffsetDateTime dataHora(Map<String, Object> linha) {
        return ((java.sql.Timestamp) linha.get("data_hora")).toInstant().atOffset(ZoneOffset.UTC);
    }
}
