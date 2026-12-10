package com.fantasygoalfather.mercado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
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
import java.math.BigDecimal;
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

/**
 * Mercado contra um Postgres real: preços iniciais (Cartola 2026 e faixa por posição), listagem com filtros,
 * ordenação e paginação, estado do mercado e acesso. Sem {@code @Transactional}: a definição dos preços é
 * um INSERT ... SELECT que precisa ver o que a importação do Cartola gravou.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiFootballFalso.Config.class})
@ActiveProfiles("test")
@WithMockUser(roles = "ADMIN")
class MercadoApiTests {

    private static final String ADMIN = "/api/admin/mercado";
    private static final OffsetDateTime ESTREIA = OffsetDateTime.of(2027, 1, 27, 21, 30, 0, 0, ZoneOffset.ofHours(-3));

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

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
    private AtletaRodadaRepository precos;

    private Temporada temporada;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE atleta_rodada, atleta_cartola_2026, partida, atleta, rodada, clube, mapeamento_externo,"
                + " api_resposta, api_cota CASCADE");
        jdbc.update("""
                UPDATE faixa_preco_inicial f SET preco = v.preco
                FROM (VALUES (1, 5.11), (2, 4.35), (3, 4.27), (4, 3.27), (5, 3.12), (6, 8.72)) AS v (posicao_id, preco)
                WHERE f.posicao_id = v.posicao_id
                """);
        temporada = temporadas.findByAtualTrue().orElseThrow();
    }

    // ---------------------------------------------------------------- preços iniciais

    @Test
    void precosIniciaisUsamOCartolaParaQuemContinuaEAFaixaParaOsNovos() throws Exception {
        Rodada primeira = rodada(1, StatusRodada.ABERTO, null);
        Clube flamengo = clubes.save(new Clube("Flamengo", "FLA", null));
        Clube palmeiras = clubes.save(new Clube("Palmeiras", "PAL", null));
        Clube athletico = clubes.save(new Clube("Atletico Paranaense", "ATP", null));
        Clube bragantino = clubes.save(new Clube("RB Bragantino", "BRA", null));
        Clube tricolor = clubes.save(new Clube("Tricolor Carioca", "TRC", null));
        Atleta pedro = atleta("Pedro", "ATA", flamengo);
        atleta("Ayrton Lucas", "ZAG", flamengo);
        atleta("Leo Ortiz", "ZAG", flamengo);
        atleta("A. Rossi", "GOL", flamengo);
        Atleta bruno = atleta("Bruno Henrique", "ATA", flamengo);
        atleta("José López", "ATA", palmeiras);
        Atleta vitor = atleta("Vitor", "MEI", palmeiras);
        atleta("Vitor", "MEI", palmeiras);
        atleta("Mycael", "GOL", athletico);
        atleta("Lucas Barbosa", "ATA", bragantino);
        atleta("Cano", "ATA", tricolor);
        Atleta semClube = atleta("Sem Clube", "MEI", null);

        // Amostra do arquivo (src/test/resources/cartola-2026-import): 7 dos 11 atletas com clube são vinculados.
        mvc.perform(post("/api/admin/cartola-2026/importacao").with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.atletasCatalogoVinculados").value(7));

        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temporada").value(2027))
                .andExpect(jsonPath("$.rodada").value(1))
                .andExpect(jsonPath("$.atletas").value(11))
                .andExpect(jsonPath("$.doCartola").value(7))
                .andExpect(jsonPath("$.pelaFaixa").value(4))
                .andExpect(jsonPath("$.cartoletasIniciais").value(100.0))
                .andExpect(jsonPath("$.timeMediano", hasSize(7)));

        // Conferido contra atletas_fim_temporada.csv da amostra: Pedro 18,50, média 7,12 em 30 jogos.
        assertPreco(pedro, primeira, "18.50", "7.12", 30);
        // Novos: faixa da posição (ATA 3,12; MEI 3,27), média 0 e 0 jogos.
        assertPreco(bruno, primeira, "3.12", "0", 0);
        assertPreco(vitor, primeira, "3.27", "0", 0);
        assertThat(precos.findByAtletaIdAndRodadaId(semClube.getId(), primeira.getId())).isEmpty();

        // Idempotente: rodar de novo não duplica e mantém os valores.
        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletas").value(11));
        assertThat(precos.countByRodadaId(primeira.getId())).isEqualTo(11);
        assertPreco(pedro, primeira, "18.50", "7.12", 30);

        // Atleta que ganha clube depois passa a ter preço na próxima execução.
        semClube.transferirPara(flamengo);
        atletas.save(semClube);
        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf())).andExpect(jsonPath("$.atletas").value(12));
        assertPreco(semClube, primeira, "3.27", "0", 0);
    }

    /**
     * Amostra real do preço final de 2026 (atletas com jogos, percentis 10/30/50/70/90 de cada posição) e dois
     * novatos por posição: o time de medianos cabe nas cartoletas iniciais em todos os esquemas.
     */
    @Test
    void timeDeMedianosCabeNasCartoletasIniciais() throws Exception {
        Rodada primeira = rodada(1, StatusRodada.ABERTO, null);
        Clube clube = clubes.save(new Clube("Clube", "CLU", null));
        Map<String, double[]> amostra = Map.of(
                "GOL", new double[] {4.25, 5.44, 6.18, 7.31, 8.56},
                "LAT", new double[] {3.31, 4.93, 6.15, 7.71, 9.90},
                "ZAG", new double[] {3.26, 4.46, 5.34, 6.35, 7.85},
                "MEI", new double[] {1.77, 3.48, 4.52, 5.71, 8.36},
                "ATA", new double[] {1.97, 3.53, 4.97, 6.78, 10.48},
                "TEC", new double[] {8.27, 8.99, 9.83, 11.00, 11.78});
        long cartolaId = 1;
        for (Map.Entry<String, double[]> posicao : amostra.entrySet()) {
            for (double preco : posicao.getValue()) {
                Atleta a = atleta(posicao.getKey() + " " + cartolaId, posicao.getKey(), clube);
                jdbc.update("""
                        INSERT INTO atleta_cartola_2026 (cartola_id, apelido, nome, posicao_id, preco, media, variacao,
                                                         jogos, atleta_id, vinculo)
                        VALUES (?, ?, ?, ?, ?, 3, 0, 20, ?, 'MANUAL')
                        """, cartolaId, a.getApelido(), a.getNome(), a.getPosicao().getId(), preco, a.getId());
                cartolaId++;
            }
            atleta("Novato A " + posicao.getKey(), posicao.getKey(), clube);
            atleta("Novato B " + posicao.getKey(), posicao.getKey(), clube);
        }

        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletas").value(42))
                .andExpect(jsonPath("$.pelaFaixa").value(12))
                // 4-3-3 com as medianas GOL 5,44 · LAT 4,93 · ZAG 4,46 · MEI 3,48 · ATA 3,53 · TEC 8,99.
                .andExpect(jsonPath("$.timeMediano[?(@.esquema == '4-3-3')].custo").value(contains(54.24)))
                .andExpect(jsonPath("$.timeMediano[?(@.cabeNasCartoletas == false)]", hasSize(0)));
        assertThat(precos.countByRodadaId(primeira.getId())).isEqualTo(42);
    }

    @Test
    void precosIniciaisExigemARodada1ComOMercadoAberto() throws Exception {
        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf())).andExpect(status().isNotFound());

        rodada(1, StatusRodada.FECHADO, null);
        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf())).andExpect(status().isConflict());
    }

    @Test
    void faixaDePrecoInicialEditavelPeloAdmin() throws Exception {
        mvc.perform(get(ADMIN + "/faixas-preco-inicial"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].posicao", contains("GOL", "LAT", "ZAG", "MEI", "ATA", "TEC")))
                .andExpect(jsonPath("$[1].preco").value(4.35));

        mvc.perform(put(ADMIN + "/faixas-preco-inicial/lat").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preco\": 5.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicao").value("LAT"))
                .andExpect(jsonPath("$.preco").value(5.5));

        Rodada primeira = rodada(1, StatusRodada.ABERTO, null);
        Atleta novo = atleta("Lateral Novo", "LAT", clubes.save(new Clube("Clube", "CLU", null)));
        mvc.perform(post(ADMIN + "/precos-iniciais").with(csrf())).andExpect(status().isOk());
        assertPreco(novo, primeira, "5.50", "0", 0);

        mvc.perform(put(ADMIN + "/faixas-preco-inicial/XYZ").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preco\": 5}"))
                .andExpect(status().isNotFound());
        mvc.perform(put(ADMIN + "/faixas-preco-inicial/GOL").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preco\": 0}"))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- listagem

    /** Mercado da rodada 1 com 6 atletas de 2 clubes. */
    private Mercado mercado() {
        Rodada primeira = rodada(1, StatusRodada.ABERTO, null);
        Clube flamengo = clubes.save(new Clube("Flamengo", "FLA", "fla.png"));
        Clube palmeiras = clubes.save(new Clube("Palmeiras", "PAL", "pal.png"));
        partidas.save(new Partida(primeira, flamengo, palmeiras, ESTREIA, StatusPartida.AGENDADA));
        Mercado m = new Mercado(primeira, flamengo, palmeiras);
        preco(atleta("Pedro", "ATA", flamengo), primeira, "18.50", "7.12", 30);
        preco(atleta("Bruno Henrique", "ATA", flamengo, StatusAtleta.CONTUNDIDO), primeira, "12.00", "5.00", 20);
        preco(atleta("Rossi", "GOL", flamengo), primeira, "12.30", "5.40", 36);
        preco(atleta("Flaco López", "ATA", palmeiras), primeira, "13.20", "5.80", 31);
        preco(atleta("Vitor", "MEI", palmeiras, StatusAtleta.DUVIDA), primeira, "3.00", "1.20", 4);
        preco(atleta("Estêvão", "ATA", palmeiras), primeira, "6.00", "8.00", 10);
        atleta("Sem Preço", "ATA", palmeiras);
        return m;
    }

    private record Mercado(Rodada rodada, Clube flamengo, Clube palmeiras) {
    }

    @Test
    void listaOMercadoDaRodadaAtualOrdenadoPorPrecoComConfronto() throws Exception {
        mercado();

        mvc.perform(get("/api/mercado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(6))
                .andExpect(jsonPath("$.content[*].apelido",
                        contains("Pedro", "Flaco López", "Rossi", "Bruno Henrique", "Estêvão", "Vitor")))
                .andExpect(jsonPath("$.content[0].preco").value(18.5))
                .andExpect(jsonPath("$.content[0].media").value(7.12))
                .andExpect(jsonPath("$.content[0].jogos").value(30))
                .andExpect(jsonPath("$.content[0].variacao").value(0))
                .andExpect(jsonPath("$.content[0].posicao").value("ATA"))
                .andExpect(jsonPath("$.content[0].status").value("PROVAVEL"))
                .andExpect(jsonPath("$.content[0].statusOrigem").value("AUTOMATICO"))
                .andExpect(jsonPath("$.content[0].ultimaPontuacao").value(nullValue()))
                .andExpect(jsonPath("$.content[0].clube.abreviacao").value("FLA"))
                .andExpect(jsonPath("$.content[0].clube.escudoUrl").value("fla.png"))
                .andExpect(jsonPath("$.content[0].confronto.adversario.abreviacao").value("PAL"))
                .andExpect(jsonPath("$.content[0].confronto.mandante").value(true))
                .andExpect(jsonPath("$.content[1].confronto.adversario.abreviacao").value("FLA"))
                .andExpect(jsonPath("$.content[1].confronto.mandante").value(false));
    }

    @Test
    void filtrosEOrdenacaoCombinados() throws Exception {
        Mercado m = mercado();

        mvc.perform(get("/api/mercado").param("posicao", "ata").param("precoMin", "6").param("precoMax", "15")
                        .param("sort", "media,desc"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Estêvão", "Flaco López", "Bruno Henrique")));

        mvc.perform(get("/api/mercado").param("clube", m.flamengo().getId().toString())
                        .param("status", "PROVAVEL").param("sort", "nome,asc"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Pedro", "Rossi")));

        mvc.perform(get("/api/mercado").param("clube", m.palmeiras().getId().toString())
                        .param("posicao", "ATA").param("status", "PROVAVEL").param("precoMax", "10"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Estêvão")));

        mvc.perform(get("/api/mercado").param("status", "CONTUNDIDO"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Bruno Henrique")));

        // Ordenação por mais de um campo: posição e depois preço crescente.
        mvc.perform(get("/api/mercado").param("sort", "posicao,asc").param("sort", "preco,asc"))
                .andExpect(jsonPath("$.content[*].apelido",
                        contains("Rossi", "Vitor", "Estêvão", "Bruno Henrique", "Flaco López", "Pedro")));
    }

    @Test
    void paginacao() throws Exception {
        mercado();

        mvc.perform(get("/api/mercado").param("size", "4").param("page", "1"))
                .andExpect(jsonPath("$.content[*].apelido", contains("Estêvão", "Vitor")))
                .andExpect(jsonPath("$.page.size").value(4))
                .andExpect(jsonPath("$.page.number").value(1))
                .andExpect(jsonPath("$.page.totalElements").value(6))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        // Além da última página: vazio, mas com o total certo.
        mvc.perform(get("/api/mercado").param("size", "4").param("page", "5"))
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page.totalElements").value(6));

        // Tamanho máximo de página: 200.
        mvc.perform(get("/api/mercado").param("size", "1000"))
                .andExpect(jsonPath("$.page.size").value(200));
    }

    @Test
    void ordenacaoPorCampoDesconhecidoResponde400() throws Exception {
        mercado();
        mvc.perform(get("/api/mercado").param("sort", "salario,desc")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/mercado").param("status", "LESIONADO")).andExpect(status().isBadRequest());
    }

    @Test
    void ultimaPontuacaoVemDaRodadaAnteriorEPrecosCongeladosDaUltimaRodadaComPreco() throws Exception {
        Mercado m = mercado();
        jdbc.update("UPDATE rodada SET status = 'CONSOLIDADA' WHERE id = ?", m.rodada().getId());
        jdbc.update("UPDATE atleta_rodada SET pontos = 11.20 WHERE preco = 18.50");
        rodada(2, StatusRodada.ABERTO, null);

        // A rodada 2 ainda não tem preços (valorização pendente): vale o preço da rodada 1.
        mvc.perform(get("/api/mercado").param("sort", "pontos,desc").param("size", "1"))
                .andExpect(jsonPath("$.page.totalElements").value(6))
                .andExpect(jsonPath("$.content[0].apelido").value("Pedro"))
                .andExpect(jsonPath("$.content[0].preco").value(18.5))
                .andExpect(jsonPath("$.content[0].ultimaPontuacao").value(11.2));

        // Rodada escolhida pelo número; rodada inexistente: 404.
        mvc.perform(get("/api/mercado").param("temporada", "2027").param("rodada", "1"))
                .andExpect(jsonPath("$.page.totalElements").value(6));
        mvc.perform(get("/api/mercado").param("rodada", "9")).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- estado do mercado

    @Test
    void statusCalculaOFechamentoPeloPrimeiroJogoValido() throws Exception {
        Mercado m = mercado();
        // Jogo adiado antes do primeiro jogo válido não conta.
        partidas.save(new Partida(m.rodada(), m.palmeiras(), m.flamengo(), ESTREIA.minusDays(1), StatusPartida.ADIADA));

        mvc.perform(get("/api/mercado/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temporada").value(2027))
                .andExpect(jsonPath("$.rodada").value(1))
                .andExpect(jsonPath("$.status").value("ABERTO"))
                // 1 min antes do 1º jogo válido (minutos_fechamento_mercado = 1): 21:29 de Brasília.
                .andExpect(jsonPath("$.fechamentoMercado").value("2027-01-28T00:29:00Z"))
                .andExpect(jsonPath("$.fechamentoCalculado").value(true))
                .andExpect(jsonPath("$.aberto").value(true))
                .andExpect(jsonPath("$.agora").exists());
    }

    @Test
    void statusUsaOFechamentoDaRodadaQuandoDefinido() throws Exception {
        rodada(1, StatusRodada.CONSOLIDADA, null);
        rodada(2, StatusRodada.FECHADO, OffsetDateTime.of(2027, 2, 3, 18, 59, 0, 0, ZoneOffset.ofHours(-3)));

        mvc.perform(get("/api/mercado/status"))
                .andExpect(jsonPath("$.rodada").value(2))
                .andExpect(jsonPath("$.status").value("FECHADO"))
                .andExpect(jsonPath("$.fechamentoMercado").value("2027-02-03T21:59:00Z"))
                .andExpect(jsonPath("$.fechamentoCalculado").value(false))
                .andExpect(jsonPath("$.aberto").value(false));
    }

    @Test
    void statusSemRodadasResponde404() throws Exception {
        mvc.perform(get("/api/mercado/status")).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- acesso

    @Test
    void semLoginResponde401() throws Exception {
        mvc.perform(get("/api/mercado").with(anonymous())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/mercado/status").with(anonymous())).andExpect(status().isUnauthorized());
        mvc.perform(post(ADMIN + "/precos-iniciais").with(anonymous()).with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void endpointsDeAdminRespondem403ParaQuemNaoEAdmin() throws Exception {
        var participante = user("participante").roles("USER");
        mvc.perform(post(ADMIN + "/precos-iniciais").with(participante).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(ADMIN + "/faixas-preco-inicial").with(participante)).andExpect(status().isForbidden());
        mvc.perform(put(ADMIN + "/faixas-preco-inicial/GOL").with(participante).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"preco\": 5}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(ADMIN + "/atletas/1/status").with(participante).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"DUVIDA\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(ADMIN + "/atletas/1/status").with(participante).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post(ADMIN + "/contundidos").with(participante).with(csrf())).andExpect(status().isForbidden());

        // O mercado em si é de todos os logados.
        mercado();
        mvc.perform(get("/api/mercado").with(participante)).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- apoio

    private Rodada rodada(int numero, StatusRodada status, OffsetDateTime fechamento) {
        return rodadas.save(new Rodada(temporada, numero, status, fechamento));
    }

    private Atleta atleta(String apelido, String posicao, Clube clube) {
        return atleta(apelido, posicao, clube, StatusAtleta.PROVAVEL);
    }

    private Atleta atleta(String apelido, String posicao, Clube clube, StatusAtleta status) {
        return atletas.save(new Atleta(apelido, apelido, posicoes.findByCodigo(posicao).orElseThrow(), clube, status));
    }

    private void preco(Atleta atleta, Rodada rodada, String preco, String media, int jogos) {
        precos.save(new AtletaRodada(atleta, rodada, new BigDecimal(preco), BigDecimal.ZERO, new BigDecimal(media),
                jogos));
    }

    private void assertPreco(Atleta atleta, Rodada rodada, String preco, String media, int jogos) {
        AtletaRodada linha = precos.findByAtletaIdAndRodadaId(atleta.getId(), rodada.getId()).orElseThrow();
        assertThat(linha.getPreco()).isEqualByComparingTo(preco);
        assertThat(linha.getMedia()).isEqualByComparingTo(media);
        assertThat(linha.getJogos()).isEqualTo(jogos);
        assertThat(linha.getVariacao()).isEqualByComparingTo("0");
        assertThat(linha.getPontos()).isNull();
    }
}
