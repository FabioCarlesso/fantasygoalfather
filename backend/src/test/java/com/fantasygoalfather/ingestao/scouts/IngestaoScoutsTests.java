package com.fantasygoalfather.ingestao.scouts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.ingestao.ApiFootballFalso;
import com.fantasygoalfather.ingestao.QuotaGuard;
import com.fantasygoalfather.ingestao.SincronizacaoService;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResultadoPartida;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResumoLote;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.Situacao;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Ingestão de scouts (#16) contra um Postgres real, com o transporte HTTP trocado pelas fixtures do spike
 * ({@link ApiFootballFalso}): 3 partidas da rodada 1 de 2024 têm {@code fixtures/players} e
 * {@code fixtures/events} reais; as outras 7 respondem vazio.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiFootballFalso.Config.class})
@ActiveProfiles("test")
class IngestaoScoutsTests {

    private static final String INTER_BAHIA = "1180355";
    private static final String CRICIUMA_JUVENTUDE = "1180364";
    private static final String PLAYERS = "fixtures/players";
    private static final String EVENTS = "fixtures/events";

    @Autowired
    private IngestaoScoutsService ingestao;

    @Autowired
    private ScoutsRepositorio repositorio;

    @Autowired
    private SincronizacaoService sincronizacao;

    @Autowired
    private ApiFootballFalso api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void catalogoSincronizado() {
        jdbc.execute("TRUNCATE partida, atleta, rodada, clube, mapeamento_externo, api_resposta, api_cota CASCADE");
        jdbc.update("DELETE FROM temporada WHERE ano = 2024");
        api.limpar();
        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(SincronizacaoService.Situacao.CONCLUIDA);
        jdbc.update("DELETE FROM api_cota");
        api.limpar();
    }

    @Test
    void ingerePartidaDe2024ComScoutsCoerentesComAsFixtures() throws Exception {
        int atletasAntes = contar("atleta");

        ResultadoPartida r = ingestao.ingerirPartida(partida(INTER_BAHIA));

        assertThat(r.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(r.requisicoes()).isEqualTo(1);
        assertThat(r.definitiva()).isTrue(); // jogo antigo: a primeira busca já é a definitiva
        assertThat(api.chamadas(PLAYERS, fixture(INTER_BAHIA))).isEqualTo(1);
        // Placar 2 x 1 e os jogadores marcaram 2 e 1: sem gol contra, sem eventos.
        assertThat(api.chamadas(EVENTS, fixture(INTER_BAHIA))).isZero();

        // Titulares e reservas dos dois times; os que faltavam no catálogo foram criados e mapeados.
        assertThat(r.atletas()).isEqualTo(46);
        assertThat(contar("participacao_partida")).isEqualTo(46);
        assertThat(contar("atleta")).isEqualTo(atletasAntes + r.atletasCriados());
        assertThat(contar("mapeamento_externo WHERE entidade = 'ATLETA'")).isEqualTo(contar("atleta"));
        assertThat(jdbc.queryForMap("""
                SELECT po.codigo AS posicao, c.nome AS clube FROM atleta a
                JOIN mapeamento_externo m ON m.entidade = 'ATLETA' AND m.id_interno = a.id
                JOIN posicao po ON po.id = a.posicao_id JOIN clube c ON c.id = a.clube_id
                WHERE m.id_externo = '452'
                """)).containsEntry("posicao", "ZAG").containsEntry("clube", "Internacional");

        // Cada atleta que entrou tem exatamente os scouts da implementação de referência do spike.
        Map<String, Map<String, Integer>> esperado = json.convertValue(
                json.readTree(ApiFootballFalso.fixture("scouts_esperados_spike.json")).path(INTER_BAHIA),
                new TypeReference<>() {
                });
        Map<Long, String> externo = idsExternos();
        Map<String, Map<String, Integer>> gravado = new HashMap<>();
        List<ScoutsNaPartida> scouts = repositorio.daPartida(partida(INTER_BAHIA));
        scouts.stream().filter(ScoutsNaPartida::entrouEmCampo)
                .forEach(s -> gravado.put(externo.get(s.atletaId()), s.scouts()));
        assertThat(gravado).isEqualTo(esperado);

        ScoutsNaPartida fernando = scoutsDe(scouts, "452");
        assertThat(fernando.clubeId()).isEqualTo(clube("Internacional"));
        assertThat(fernando.paraCalculo().quantidade("G")).isEqualTo(1);
        assertThat(fernando.minutos()).isPositive();
        assertThat(fernando.manuais()).isEmpty();
        // Reserva que não entrou fica registrado, sem scouts.
        assertThat(scouts).filteredOn(s -> !s.entrouEmCampo()).isNotEmpty();
    }

    @Test
    void reprocessarARodadaNaoDuplicaENaoFazRequisicoes() {
        ResumoLote rodada = ingestao.ingerirRodada(2024, 1);

        assertThat(rodada.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(rodada.partidas()).hasSize(10);
        assertThat(rodada.requisicoes()).isEqualTo(10);
        assertThat(rodada.partidas()).filteredOn(p -> p.situacao() == Situacao.CONCLUIDA).hasSize(3);
        assertThat(rodada.partidas()).filteredOn(p -> p.situacao() == Situacao.SEM_DADOS).hasSize(7);
        int participacoes = contar("participacao_partida");
        int scouts = contar("scout_atleta_partida");
        int atletas = contar("atleta");
        assertThat(participacoes).isEqualTo(3 * 46);
        int chamadas = api.total();

        ResumoLote reprocessada = ingestao.reprocessarRodada(2024, 1);

        assertThat(reprocessada.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(reprocessada.requisicoes()).isZero();
        assertThat(api.total()).isEqualTo(chamadas);
        assertThat(contar("participacao_partida")).isEqualTo(participacoes);
        assertThat(contar("scout_atleta_partida")).isEqualTo(scouts);
        assertThat(contar("atleta")).isEqualTo(atletas);

        // Ingerir de novo partidas já definitivas também não busca nada.
        assertThat(ingestao.ingerirRodada(2024, 1).requisicoes()).isZero();
        assertThat(api.total()).isEqualTo(chamadas);
        assertThat(contar("scout_atleta_partida")).isEqualTo(scouts);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void correcaoManualSobreviveANovaIngestaoEAoReprocessamento() throws Exception {
        long partida = partida(INTER_BAHIA);
        ingestao.ingerirPartida(partida);
        long fernando = atleta("452");
        long reserva = jdbc.queryForObject("""
                SELECT atleta_id FROM participacao_partida WHERE partida_id = ? AND NOT entrou_em_campo LIMIT 1
                """, Long.class, partida);

        mvc.perform(put("/api/admin/scouts/partidas/{p}/atletas/{a}", partida, fernando).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scouts\": {\"G\": 2, \"ca\": 0}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].scouts.G").value(2))
                .andExpect(jsonPath("$[0].scouts.CA").value(0));
        mvc.perform(put("/api/admin/scouts/partidas/{p}/atletas/{a}", partida, reserva).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scouts\": {\"CV\": 1}, \"entrouEmCampo\": true, \"minutos\": 5}"))
                .andExpect(status().isOk());

        ingestao.reprocessarRodada(2024, 1);
        // Força uma nova busca na API (como a confirmação do dia seguinte).
        jdbc.update("DELETE FROM ingestao_partida");
        assertThat(ingestao.ingerirPartida(partida).requisicoes()).isEqualTo(1);

        ScoutsNaPartida corrigido = scoutsDe(repositorio.daPartida(partida), "452");
        assertThat(corrigido.scouts()).containsEntry("G", 2).containsEntry("CA", 0).containsEntry("DS", 2)
                .containsEntry("FC", 2);
        assertThat(corrigido.manuais()).containsExactlyInAnyOrder("G", "CA");
        ScoutsNaPartida reservaCorrigido = repositorio.daPartida(partida).stream()
                .filter(s -> s.atletaId() == reserva).findFirst().orElseThrow();
        assertThat(reservaCorrigido.entrouEmCampo()).isTrue();
        assertThat(reservaCorrigido.minutos()).isEqualTo(5);
        assertThat(reservaCorrigido.participacaoManual()).isTrue();
        assertThat(reservaCorrigido.scouts()).containsEntry("CV", 1);
        assertThat(contar("participacao_partida")).isEqualTo(46);

        mvc.perform(put("/api/admin/scouts/partidas/{p}/atletas/{a}", partida, fernando).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"scouts\": {\"XX\": 1}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/scouts/partidas/{p}/atletas/{a}", partida, 999_999).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"scouts\": {\"G\": 1}}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void eventosSoSaoBuscadosQuandoOPlacarIndicaGolContra() throws Exception {
        long partida = partida(CRICIUMA_JUVENTUDE);
        // Criciuma 2 x 1, mas os jogadores do Criciuma marcaram só 1: houve gol contra a favor.
        jdbc.update("UPDATE partida SET placar_casa = 2 WHERE id = ?", partida);
        Map<String, Object> eventos = json.readValue(ApiFootballFalso.fixture("fixture_1180364_events.json"),
                new TypeReference<>() {
                });
        @SuppressWarnings("unchecked")
        List<Object> lista = (List<Object>) eventos.get("response");
        lista.add(Map.of("type", "Goal", "detail", "Own Goal", "team", Map.of("id", 140),
                "player", Map.of("id", 70368, "name", "João Lucas")));
        api.responder(EVENTS, fixture(CRICIUMA_JUVENTUDE), json.writeValueAsString(eventos));

        ResultadoPartida r = ingestao.ingerirPartida(partida);

        assertThat(r.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(r.requisicoes()).isEqualTo(2);
        assertThat(api.chamadas(EVENTS, fixture(CRICIUMA_JUVENTUDE))).isEqualTo(1);
        assertThat(scoutsDe(repositorio.daPartida(partida), "70368").scouts()).containsEntry("GC", 1);

        // Reprocessar lê os eventos do cache.
        ingestao.reprocessarRodada(2024, 1);
        assertThat(api.chamadas(EVENTS, fixture(CRICIUMA_JUVENTUDE))).isEqualTo(1);
        assertThat(scoutsDe(repositorio.daPartida(partida), "70368").scouts()).containsEntry("GC", 1);
    }

    @Test
    void reprocessarSemOsEventosNoCacheDeixaOGcPendenteSemRequisicao() {
        long partida = partida(CRICIUMA_JUVENTUDE);
        ingestao.ingerirPartida(partida);
        // O placar foi corrigido depois: agora indica gol contra, mas os eventos nunca foram buscados.
        jdbc.update("UPDATE partida SET placar_casa = 2 WHERE id = ?", partida);
        int chamadas = api.total();

        ResumoLote reprocessada = ingestao.reprocessarRodada(2024, 1);

        assertThat(api.total()).isEqualTo(chamadas);
        assertThat(reprocessada.partidas()).filteredOn(p -> p.partidaId() == partida)
                .singleElement().extracting(ResultadoPartida::situacao).isEqualTo(Situacao.PARCIAL);
        assertThat(jdbc.queryForObject("SELECT eventos_pendentes FROM ingestao_partida WHERE partida_id = ?",
                Boolean.class, partida)).isTrue();

        // A ingestão seguinte busca só os eventos (os jogadores já são definitivos).
        ResultadoPartida r = ingestao.ingerirPartida(partida);
        assertThat(r.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(r.requisicoes()).isEqualTo(1);
        assertThat(api.chamadas(PLAYERS, fixture(CRICIUMA_JUVENTUDE))).isEqualTo(1);
        assertThat(api.chamadas(EVENTS, fixture(CRICIUMA_JUVENTUDE))).isEqualTo(1);
    }

    @Test
    void estatisticasDePartidaEncerradaSaoBuscadasNoMaximoDuasVezes() {
        long partida = partida(INTER_BAHIA);
        Map<String, String> fixture = fixture(INTER_BAHIA);

        // Acabou de terminar: ainda não busca.
        inicioHa(partida, Duration.ofHours(1));
        assertThat(ingestao.ingerirPartida(partida).situacao()).isEqualTo(Situacao.AGUARDANDO);
        assertThat(api.chamadas(PLAYERS, fixture)).isZero();

        // ~2 h após o fim: primeira busca, provisória.
        inicioHa(partida, Duration.ofHours(5));
        ResultadoPartida primeira = ingestao.ingerirPartida(partida);
        assertThat(primeira.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(primeira.definitiva()).isFalse();
        assertThat(api.chamadas(PLAYERS, fixture)).isEqualTo(1);

        // Antes do dia seguinte: só o cache.
        assertThat(ingestao.ingerirPartida(partida).requisicoes()).isZero();
        assertThat(api.chamadas(PLAYERS, fixture)).isEqualTo(1);

        // Dia seguinte: confirmação, definitiva.
        inicioHa(partida, Duration.ofHours(25));
        ResultadoPartida confirmacao = ingestao.ingerirPartida(partida);
        assertThat(confirmacao.requisicoes()).isEqualTo(1);
        assertThat(confirmacao.definitiva()).isTrue();
        assertThat(api.chamadas(PLAYERS, fixture)).isEqualTo(2);

        // Depois disso, imutável.
        inicioHa(partida, Duration.ofDays(10));
        assertThat(ingestao.ingerirPartida(partida).situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(api.chamadas(PLAYERS, fixture)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT buscas FROM ingestao_partida WHERE partida_id = ?", Integer.class,
                partida)).isEqualTo(2);
    }

    @Test
    void partidaNaoEncerradaNaoEBuscada() {
        long partida = partida(INTER_BAHIA);
        jdbc.update("UPDATE partida SET status = 'AGENDADA' WHERE id = ?", partida);

        assertThat(ingestao.ingerirPartida(partida).situacao()).isEqualTo(Situacao.NAO_ENCERRADA);
        assertThat(api.total()).isZero();
    }

    @Test
    void naReservaDaCotaAIngestaoAdiaSemFalhar() {
        jdbc.update("INSERT INTO api_cota (dia, requisicoes) VALUES (?, 80)", LocalDate.now(ZoneOffset.UTC));

        ResumoLote rodada = ingestao.ingerirRodada(2024, 1);

        assertThat(rodada.situacao()).isEqualTo(Situacao.ADIADA);
        assertThat(rodada.partidas()).singleElement().extracting(ResultadoPartida::situacao)
                .isEqualTo(Situacao.ADIADA);
        assertThat(api.total()).isZero();
        assertThat(contar("ingestao_partida")).isZero();
    }

    @Test
    void backfillRespeitaOOrcamentoEProcessaDaMaisAntigaParaAMaisNova() {
        ResumoLote primeiro = ingestao.backfill(2);

        assertThat(primeiro.situacao()).isEqualTo(Situacao.ADIADA);
        assertThat(primeiro.requisicoes()).isEqualTo(2);
        assertThat(api.total()).isEqualTo(2);
        // As duas partidas de sábado (13/04) primeiro.
        assertThat(primeiro.partidas()).extracting(ResultadoPartida::partidaId)
                .containsExactly(partida(INTER_BAHIA), partida(CRICIUMA_JUVENTUDE));

        ResumoLote segundo = ingestao.backfill(80);
        assertThat(segundo.situacao()).isEqualTo(Situacao.CONCLUIDA);
        assertThat(segundo.requisicoes()).isEqualTo(8);
        assertThat(segundo.partidas()).hasSize(8);

        ResumoLote nada = ingestao.backfill(80);
        assertThat(nada.partidas()).isEmpty();
        assertThat(api.total()).isEqualTo(10);

        // Orçamento zerado: nem começa.
        jdbc.update("DELETE FROM ingestao_partida");
        assertThat(ingestao.backfill(0).requisicoes()).isZero();
        assertThat(api.total()).isEqualTo(10);
    }

    @Test
    void semOrcamentoParaOsEventosGravaSemGcEBuscaOsEventosDepois() throws Exception {
        long partida = partida(CRICIUMA_JUVENTUDE);
        jdbc.update("UPDATE partida SET status = 'AGENDADA' WHERE id <> ?", partida);
        jdbc.update("UPDATE partida SET placar_casa = 2 WHERE id = ?", partida);

        ResumoLote primeiro = ingestao.backfill(1);

        assertThat(primeiro.partidas()).singleElement().extracting(ResultadoPartida::situacao)
                .isEqualTo(Situacao.PARCIAL);
        assertThat(api.chamadas(EVENTS, fixture(CRICIUMA_JUVENTUDE))).isZero();
        assertThat(contar("participacao_partida")).isEqualTo(46);

        ResumoLote segundo = ingestao.backfill(1);

        assertThat(segundo.partidas()).singleElement().extracting(ResultadoPartida::situacao)
                .isEqualTo(Situacao.CONCLUIDA);
        assertThat(api.chamadas(PLAYERS, fixture(CRICIUMA_JUVENTUDE))).isEqualTo(1);
        assertThat(api.chamadas(EVENTS, fixture(CRICIUMA_JUVENTUDE))).isEqualTo(1);
        assertThat(ingestao.backfill(1).partidas()).isEmpty();
    }

    @Test
    void backfillParaNaReservaDaCota() {
        jdbc.update("INSERT INTO api_cota (dia, requisicoes) VALUES (?, 79)", LocalDate.now(ZoneOffset.UTC));

        ResumoLote resumo = ingestao.backfill(80);

        assertThat(resumo.situacao()).isEqualTo(Situacao.ADIADA);
        assertThat(api.total()).isEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminIngerePartidaERodadaSobDemanda() throws Exception {
        long partida = partida(INTER_BAHIA);
        mvc.perform(post("/api/admin/scouts/partidas/{p}/ingestao", partida).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.atletas").value(46));
        mvc.perform(get("/api/admin/scouts/partidas/{p}", partida))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(46));
        mvc.perform(post("/api/admin/scouts/partidas/{p}/ingestao", 999_999).with(csrf()))
                .andExpect(status().isNotFound());

        Optional<ResumoLote> anterior = ingestao.ultimoLote();
        mvc.perform(post("/api/admin/scouts/rodadas/1/ingestao").with(csrf()))
                .andExpect(status().isAccepted());
        long limite = System.currentTimeMillis() + 30_000;
        while ((ingestao.ultimoLote().equals(anterior) || ingestao.emAndamento())
                && System.currentTimeMillis() < limite) {
            Thread.sleep(50);
        }
        mvc.perform(get("/api/admin/scouts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emAndamento").value(false))
                .andExpect(jsonPath("$.ultimoLote.operacao").value("ingestao-rodada"))
                .andExpect(jsonPath("$.ultimoLote.situacao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.ultimoLote.rodada").value(1));

        int chamadas = api.total();
        mvc.perform(post("/api/admin/scouts/rodadas/1/reprocessamento").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requisicoes").value(0));
        assertThat(api.total()).isEqualTo(chamadas);
    }

    @Test
    @WithMockUser
    void endpointsSoParaAdmin() throws Exception {
        long partida = partida(INTER_BAHIA);
        mvc.perform(get("/api/admin/scouts")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/scouts/partidas/{p}", partida)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/scouts/partidas/{p}/ingestao", partida).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/scouts/rodadas/1/ingestao").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/scouts/rodadas/1/reprocessamento").with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/scouts/partidas/{p}/atletas/1", partida).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"scouts\": {\"G\": 1}}"))
                .andExpect(status().isForbidden());
        assertThat(api.total()).isZero();
        assertThat(contar("scout_atleta_partida")).isZero();
    }

    private void inicioHa(long partida, Duration tempo) {
        jdbc.update("UPDATE partida SET data_hora = ? WHERE id = ?", Timestamp.from(Instant.now().minus(tempo)),
                partida);
    }

    private static Map<String, String> fixture(String idExterno) {
        return Map.of("fixture", idExterno);
    }

    private ScoutsNaPartida scoutsDe(List<ScoutsNaPartida> scouts, String idExterno) {
        long id = atleta(idExterno);
        return scouts.stream().filter(s -> s.atletaId() == id).findFirst().orElseThrow();
    }

    private long partida(String idExterno) {
        return jdbc.queryForObject("""
                SELECT id_interno FROM mapeamento_externo
                WHERE entidade = 'PARTIDA' AND provedor = 'API_FOOTBALL' AND id_externo = ?
                """, Long.class, idExterno);
    }

    private long atleta(String idExterno) {
        return jdbc.queryForObject("""
                SELECT id_interno FROM mapeamento_externo
                WHERE entidade = 'ATLETA' AND provedor = 'API_FOOTBALL' AND id_externo = ?
                """, Long.class, idExterno);
    }

    private long clube(String nome) {
        return jdbc.queryForObject("SELECT id FROM clube WHERE nome = ?", Long.class, nome);
    }

    private Map<Long, String> idsExternos() {
        Map<Long, String> mapa = new HashMap<>();
        jdbc.query("SELECT id_interno, id_externo FROM mapeamento_externo WHERE entidade = 'ATLETA'",
                rs -> {
                    mapa.put(rs.getLong(1), rs.getString(2));
                });
        return mapa;
    }

    private int contar(String tabela) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabela, Integer.class);
    }
}
