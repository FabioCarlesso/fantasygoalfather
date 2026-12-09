package com.fantasygoalfather.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** APIs de leitura do catálogo, contra um Postgres real com as migrations aplicadas. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
@WithMockUser
class CatalogoControllerTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TemporadaRepository temporadas;

    @Autowired
    private RodadaRepository rodadas;

    @Autowired
    private ClubeRepository clubes;

    @Autowired
    private PosicaoRepository posicoes;

    @Autowired
    private AtletaRepository atletas;

    @Autowired
    private PartidaRepository partidas;

    private Temporada temporada;
    private Clube flamengo;
    private Clube palmeiras;

    @BeforeEach
    void popular() {
        temporada = temporadas.findByAtualTrue().orElseThrow();
        flamengo = clubes.save(new Clube("Flamengo", "FLA", null));
        palmeiras = clubes.save(new Clube("Palmeiras", "PAL", null));

        Posicao ata = posicoes.findByCodigo("ATA").orElseThrow();
        Posicao gol = posicoes.findByCodigo("GOL").orElseThrow();
        atletas.save(new Atleta("Pedro Guilherme", "Pedro", ata, flamengo, StatusAtleta.PROVAVEL));
        atletas.save(new Atleta("Bruno Henrique", "Bruno Henrique", ata, flamengo, StatusAtleta.CONTUNDIDO));
        atletas.save(new Atleta("Agustín Rossi", "Rossi", gol, flamengo, StatusAtleta.PROVAVEL));
        atletas.save(new Atleta("José López", "Flaco López", ata, palmeiras, StatusAtleta.SUSPENSO));
    }

    private Rodada rodada(int numero, StatusRodada status) {
        return rodadas.save(new Rodada(temporada, numero, status,
                OffsetDateTime.of(2027, 1, 27, 21, 29, 0, 0, ZoneOffset.ofHours(-3)).plusWeeks(numero - 1L)));
    }

    @Test
    void migrationsCriamPosicoesEsquemasETemporadaAtual() {
        assertThat(posicoes.findAll())
                .extracting(Posicao::getCodigo)
                .containsExactlyInAnyOrder("GOL", "LAT", "ZAG", "MEI", "ATA", "TEC");
        assertThat(temporada.getAno()).isEqualTo(2027);
    }

    @Test
    void listaRodadasPaginadas() throws Exception {
        rodada(1, StatusRodada.CONSOLIDADA);
        rodada(2, StatusRodada.ABERTO);
        rodada(3, StatusRodada.ABERTO);

        mvc.perform(get("/api/rodadas").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].numero").value(1))
                .andExpect(jsonPath("$.content[0].temporada").value(2027))
                .andExpect(jsonPath("$.content[0].status").value("CONSOLIDADA"))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));
    }

    @Test
    void rodadaAtualEhAPrimeiraNaoConsolidada() throws Exception {
        rodada(1, StatusRodada.CONSOLIDADA);
        rodada(2, StatusRodada.FECHADO);
        rodada(3, StatusRodada.ABERTO);

        mvc.perform(get("/api/rodadas/atual"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(2))
                .andExpect(jsonPath("$.status").value("FECHADO"));
    }

    @Test
    void rodadaAtualNoFimDaTemporadaEhAUltima() throws Exception {
        rodada(1, StatusRodada.CONSOLIDADA);
        rodada(2, StatusRodada.CONSOLIDADA);

        mvc.perform(get("/api/rodadas/atual"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(2));
    }

    @Test
    void rodadaAtualSemRodadasResponde404() throws Exception {
        mvc.perform(get("/api/rodadas/atual"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void temporadaInexistenteResponde404() throws Exception {
        mvc.perform(get("/api/rodadas").param("temporada", "1999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void listaPartidasDaRodada() throws Exception {
        Rodada primeira = rodada(1, StatusRodada.ABERTO);
        partidas.save(new Partida(primeira, flamengo, palmeiras,
                OffsetDateTime.of(2027, 1, 27, 21, 30, 0, 0, ZoneOffset.ofHours(-3)), StatusPartida.AGENDADA));

        mvc.perform(get("/api/rodadas/1/partidas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].rodada").value(1))
                .andExpect(jsonPath("$.content[0].casa.abreviacao").value("FLA"))
                .andExpect(jsonPath("$.content[0].visitante.abreviacao").value("PAL"))
                .andExpect(jsonPath("$.content[0].status").value("AGENDADA"));
    }

    @Test
    void partidasDeRodadaInexistenteResponde404() throws Exception {
        mvc.perform(get("/api/rodadas/38/partidas")).andExpect(status().isNotFound());
    }

    @Test
    void listaClubesOrdenadosPorNome() throws Exception {
        mvc.perform(get("/api/clubes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].abreviacao", contains("FLA", "PAL")));
    }

    @Test
    void listaAtletasSemFiltro() throws Exception {
        mvc.perform(get("/api/atletas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].apelido").value("Bruno Henrique"));
    }

    @Test
    void filtraAtletasPorClubePosicaoEStatus() throws Exception {
        mvc.perform(get("/api/atletas").param("clube", flamengo.getId().toString()))
                .andExpect(jsonPath("$.page.totalElements").value(3));

        mvc.perform(get("/api/atletas").param("posicao", "ata"))
                .andExpect(jsonPath("$.page.totalElements").value(3));

        mvc.perform(get("/api/atletas").param("status", "SUSPENSO"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Flaco López")))
                .andExpect(jsonPath("$.content[0].clube.abreviacao").value("PAL"))
                .andExpect(jsonPath("$.content[0].posicao").value("ATA"));

        mvc.perform(get("/api/atletas")
                        .param("clube", flamengo.getId().toString())
                        .param("posicao", "ATA")
                        .param("status", "PROVAVEL"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Pedro")));
    }

    @Test
    void statusDeAtletaInvalidoResponde400() throws Exception {
        mvc.perform(get("/api/atletas").param("status", "LESIONADO")).andExpect(status().isBadRequest());
    }

    @Test
    void ordenacaoPorCampoInexistenteResponde400() throws Exception {
        mvc.perform(get("/api/atletas").param("sort", "naoExiste")).andExpect(status().isBadRequest());
    }

    @Test
    void semAutenticacaoResponde401() throws Exception {
        mvc.perform(get("/api/clubes").with(anonymous())).andExpect(status().isUnauthorized());
    }
}
