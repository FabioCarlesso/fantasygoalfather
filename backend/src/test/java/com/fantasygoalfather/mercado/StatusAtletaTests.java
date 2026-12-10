package com.fantasygoalfather.mercado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
import com.fantasygoalfather.catalogo.MapeamentoExterno;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Entidade;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.MapeamentoExternoRepository;
import com.fantasygoalfather.catalogo.OrigemStatus;
import com.fantasygoalfather.catalogo.Partida;
import com.fantasygoalfather.catalogo.PartidaRepository;
import com.fantasygoalfather.catalogo.PosicaoRepository;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.ingestao.ApiFootballFalso;
import com.fantasygoalfather.ingestao.QuotaGuard;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.ResultActions;

/**
 * Status dos atletas: contundidos pela API-Football ({@code /injuries}, fixture escrita à mão no formato da
 * v3, sem rede) e edição manual do ADMIN, que prevalece sobre o automático.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiFootballFalso.Config.class})
@ActiveProfiles("test")
@WithMockUser(roles = "ADMIN")
class StatusAtletaTests {

    private static final Map<String, String> LESOES_2024 = Map.of("league", "71", "season", "2024");
    private static final String ADMIN = "/api/admin/mercado";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApiFootballFalso api;

    @Autowired
    private QuotaGuard quota;

    @Autowired
    private TemporadaRepository temporadas;

    @Autowired
    private RodadaRepository rodadas;

    @Autowired
    private ClubeRepository clubes;

    @Autowired
    private AtletaRepository atletas;

    @Autowired
    private PosicaoRepository posicoes;

    @Autowired
    private PartidaRepository partidas;

    @Autowired
    private MapeamentoExternoRepository mapeamentos;

    /** Listado na rodada por lesão: vira contundido. */
    private Atleta lesionado;
    /** Listado, mas com status manual do ADMIN. */
    private Atleta manual;
    /** Listado por suspensão: fica para a consolidação (#18). */
    private Atleta suspenso;
    /** Listado para uma partida de outra rodada. */
    private Atleta outraRodada;
    /** Listado como dúvida ("Questionable"): também fica fora, vira contundido. */
    private Atleta duvida;
    /** Contundido automático que saiu da lista: volta a provável. */
    private Atleta recuperado;
    /** Contundido manual que não está na lista: não muda. */
    private Atleta contundidoManual;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE atleta_rodada, atleta_cartola_2026, partida, atleta, rodada, clube, mapeamento_externo,"
                + " api_resposta, api_cota CASCADE");
        jdbc.update("DELETE FROM temporada WHERE ano = 2024");
        api.limpar();
    }

    /** Temporada 2024 (replay), rodada 1 com a partida 900001 e rodada 2 com a 899999 da fixture. */
    private void catalogo() {
        Temporada t2024 = temporadas.save(new Temporada(2024, false));
        Rodada primeira = rodadas.save(new Rodada(t2024, 1, StatusRodada.ABERTO, null));
        Rodada segunda = rodadas.save(new Rodada(t2024, 2, StatusRodada.ABERTO, null));
        Clube flamengo = clubes.save(new Clube("Flamengo", "FLA", null));
        Clube palmeiras = clubes.save(new Clube("Palmeiras", "PAL", null));
        OffsetDateTime data = OffsetDateTime.of(2024, 4, 13, 21, 30, 0, 0, ZoneOffset.UTC);
        mapear(Entidade.PARTIDA, partidas.save(new Partida(primeira, flamengo, palmeiras, data,
                StatusPartida.AGENDADA)).getId(), "900001");
        mapear(Entidade.PARTIDA, partidas.save(new Partida(segunda, palmeiras, flamengo, data.plusWeeks(1),
                StatusPartida.AGENDADA)).getId(), "899999");

        lesionado = atleta("Lesionado", flamengo, StatusAtleta.PROVAVEL, "7001");
        manual = atleta("Manual", flamengo, StatusAtleta.PROVAVEL, "7002");
        manual.definirStatusManual(StatusAtleta.DUVIDA);
        manual = atletas.save(manual);
        suspenso = atleta("Suspenso", palmeiras, StatusAtleta.PROVAVEL, "7003");
        outraRodada = atleta("Outra Rodada", palmeiras, StatusAtleta.PROVAVEL, "7004");
        duvida = atleta("Dúvida", palmeiras, StatusAtleta.PROVAVEL, "7005");
        recuperado = atleta("Recuperado", palmeiras, StatusAtleta.CONTUNDIDO, "7006");
        contundidoManual = atleta("Contundido Manual", palmeiras, StatusAtleta.PROVAVEL, "7007");
        contundidoManual.definirStatusManual(StatusAtleta.CONTUNDIDO);
        contundidoManual = atletas.save(contundidoManual);

        api.responder("injuries", LESOES_2024, ApiFootballFalso.fixture("injuries_71_2024.json"));
    }

    @Test
    void listadosNaRodadaViramContundidosComUmaRequisicaoEDepoisCache() throws Exception {
        catalogo();

        contundidos()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.temporada").value(2024))
                .andExpect(jsonPath("$.rodada").value(1))
                // 7001, 7002, 7005 e 7999 (sem atleta no catálogo); 7003 é suspensão e 7004 é de outra rodada.
                .andExpect(jsonPath("$.desfalques").value(4))
                .andExpect(jsonPath("$.contundidos").value(2))
                .andExpect(jsonPath("$.manuaisPreservados").value(1))
                .andExpect(jsonPath("$.semMapeamento").value(1))
                .andExpect(jsonPath("$.recuperados").value(1));

        assertStatus(lesionado, StatusAtleta.CONTUNDIDO, OrigemStatus.AUTOMATICO);
        assertStatus(duvida, StatusAtleta.CONTUNDIDO, OrigemStatus.AUTOMATICO);
        assertStatus(manual, StatusAtleta.DUVIDA, OrigemStatus.MANUAL);
        assertStatus(suspenso, StatusAtleta.PROVAVEL, OrigemStatus.AUTOMATICO);
        assertStatus(outraRodada, StatusAtleta.PROVAVEL, OrigemStatus.AUTOMATICO);
        assertStatus(recuperado, StatusAtleta.PROVAVEL, OrigemStatus.AUTOMATICO);
        assertStatus(contundidoManual, StatusAtleta.CONTUNDIDO, OrigemStatus.MANUAL);

        // De novo na mesma rodada: servido do cache, sem gastar cota.
        contundidos().andExpect(status().isOk()).andExpect(jsonPath("$.contundidos").value(2));
        assertThat(api.chamadas("injuries", LESOES_2024)).isEqualTo(1);
        assertThat(quota.consumoHoje()).isEqualTo(1);

        // A outra rodada filtra pela partida dela.
        contundidos("2").andExpect(jsonPath("$.desfalques").value(1)).andExpect(jsonPath("$.contundidos").value(1));
        assertStatus(outraRodada, StatusAtleta.CONTUNDIDO, OrigemStatus.AUTOMATICO);
        assertStatus(lesionado, StatusAtleta.PROVAVEL, OrigemStatus.AUTOMATICO);
        assertThat(api.chamadas("injuries", LESOES_2024)).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM execucao_job WHERE job = ? AND status = 'SUCESSO'",
                Integer.class, StatusAtletaService.JOB_CONTUNDIDOS)).isGreaterThanOrEqualTo(3);
    }

    @Test
    void statusManualPrevaleceSobreOsContundidosAteVoltarAoAutomatico() throws Exception {
        catalogo();

        mvc.perform(put(ADMIN + "/atletas/" + lesionado.getId() + "/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"PROVAVEL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROVAVEL"))
                .andExpect(jsonPath("$.statusOrigem").value("MANUAL"));

        contundidos().andExpect(jsonPath("$.manuaisPreservados").value(2));
        assertStatus(lesionado, StatusAtleta.PROVAVEL, OrigemStatus.MANUAL);

        mvc.perform(delete(ADMIN + "/atletas/" + lesionado.getId() + "/status").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROVAVEL"))
                .andExpect(jsonPath("$.statusOrigem").value("AUTOMATICO"));

        // De volta ao automático, a próxima atualização (do cache) o marca de novo.
        contundidos().andExpect(jsonPath("$.contundidos").value(2));
        assertStatus(lesionado, StatusAtleta.CONTUNDIDO, OrigemStatus.AUTOMATICO);
        assertThat(api.chamadas("injuries", LESOES_2024)).isEqualTo(1);
    }

    @Test
    void semCotaAdiaSemMudarNada() throws Exception {
        catalogo();
        jdbc.update("INSERT INTO api_cota (dia, requisicoes) VALUES (?, ?)", LocalDate.now(ZoneOffset.UTC),
                quota.limiteDiario());

        contundidos()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ADIADA"))
                .andExpect(jsonPath("$.contundidos").value(0));
        assertThat(api.chamadas("injuries", LESOES_2024)).isZero();
        assertStatus(lesionado, StatusAtleta.PROVAVEL, OrigemStatus.AUTOMATICO);
        assertStatus(recuperado, StatusAtleta.CONTUNDIDO, OrigemStatus.AUTOMATICO);
    }

    @Test
    void edicaoDeStatusValidaAtletaEStatus() throws Exception {
        mvc.perform(put(ADMIN + "/atletas/999999/status").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"DUVIDA\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(ADMIN + "/atletas/999999/status").with(csrf())).andExpect(status().isNotFound());

        catalogo();
        mvc.perform(put(ADMIN + "/atletas/" + lesionado.getId() + "/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"LESIONADO\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(ADMIN + "/atletas/" + lesionado.getId() + "/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    private ResultActions contundidos() throws Exception {
        return contundidos(null);
    }

    private ResultActions contundidos(String rodada) throws Exception {
        var requisicao = post(ADMIN + "/contundidos").with(csrf()).param("temporada", "2024");
        if (rodada != null) {
            requisicao.param("rodada", rodada);
        }
        return mvc.perform(requisicao);
    }

    private Atleta atleta(String apelido, Clube clube, StatusAtleta status, String idApiFootball) {
        Atleta atleta = atletas.save(new Atleta(apelido, apelido, posicoes.findByCodigo("MEI").orElseThrow(), clube,
                status));
        mapear(Entidade.ATLETA, atleta.getId(), idApiFootball);
        return atleta;
    }

    private void mapear(Entidade entidade, Long id, String idExterno) {
        mapeamentos.save(new MapeamentoExterno(entidade, id, Provedor.API_FOOTBALL, idExterno));
    }

    private void assertStatus(Atleta atleta, StatusAtleta status, OrigemStatus origem) {
        Atleta atual = atletas.findById(atleta.getId()).orElseThrow();
        assertThat(atual.getStatus()).as(atleta.getApelido()).isEqualTo(status);
        assertThat(atual.getStatusOrigem()).as(atleta.getApelido()).isEqualTo(origem);
    }
}
