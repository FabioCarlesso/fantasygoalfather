package com.fantasygoalfather.ingestao.cartola;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Entidade;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.MapeamentoExternoRepository;
import com.fantasygoalfather.catalogo.PosicaoRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.ingestao.cartola.AtletaCartola2026.TipoVinculo;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importação do arquivo do Cartola 2026 a partir da amostra em {@code src/test/resources/cartola-2026-import}
 * e vínculo com um catálogo montado como a sincronização da API-Football deixaria (defensores como ZAG).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
@WithMockUser(roles = "ADMIN")
class ImportacaoCartolaApiTests {

    private static final String BASE = "/api/admin/cartola-2026";
    private static final Path AMOSTRA = Path.of("src/test/resources/cartola-2026-import");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ClubeRepository clubes;

    @Autowired
    private AtletaRepository atletas;

    @Autowired
    private PosicaoRepository posicoes;

    @Autowired
    private MapeamentoExternoRepository mapeamentos;

    @Autowired
    private AtletaCartola2026Repository arquivo;

    private Atleta pedro;
    private Atleta ayrton;
    private Atleta rossi;
    private Atleta vitor1;
    private Atleta cano;
    private Clube tricolor;

    @BeforeEach
    void catalogoComoAApiFootballDeixaria() {
        Clube flamengo = clubes.save(new Clube("Flamengo", "FLA", null));
        Clube palmeiras = clubes.save(new Clube("Palmeiras", "PAL", null));
        Clube athletico = clubes.save(new Clube("Atletico Paranaense", "ATP", null));
        Clube bragantino = clubes.save(new Clube("RB Bragantino", "BRA", null));
        // Nome que não casa com "FLU": exige o vínculo manual do clube.
        tricolor = clubes.save(new Clube("Tricolor Carioca", "TRC", null));

        pedro = atleta("Pedro", "Pedro", "ATA", flamengo);
        ayrton = atleta("Ayrton Lucas", "Ayrton Lucas", "ZAG", flamengo);
        atleta("Leo Ortiz", "Leo Ortiz", "ZAG", flamengo);
        rossi = atleta("A. Rossi", "A. Rossi", "GOL", flamengo);
        atleta("Bruno Henrique", "Bruno Henrique", "ATA", flamengo);
        atleta("José Manuel López", "José López", "ATA", palmeiras);
        // Dois "Vitor" no mesmo clube e posição: ambíguo, fica para o vínculo manual.
        vitor1 = atleta("Vitor", "Vitor", "MEI", palmeiras);
        atleta("Vitor", "Vitor", "MEI", palmeiras);
        atleta("Mycael", "Mycael", "GOL", athletico);
        atleta("Lucas Barbosa", "Lucas Barbosa", "ATA", bragantino);
        cano = atleta("Germán Cano", "Cano", "ATA", tricolor);
    }

    private Atleta atleta(String nome, String apelido, String posicao, Clube clube) {
        return atletas.save(new Atleta(nome, apelido, posicoes.findByCodigo(posicao).orElseThrow(), clube,
                StatusAtleta.PROVAVEL));
    }

    @Test
    void importaOArquivoEVinculaPorNomeEClube() throws Exception {
        mvc.perform(post(BASE + "/importacao").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletasLidos").value(10))
                .andExpect(jsonPath("$.novos").value(10))
                .andExpect(jsonPath("$.atualizados").value(0))
                .andExpect(jsonPath("$.clubesVinculadosAgora").value(4))
                .andExpect(jsonPath("$.atletasVinculadosAgora").value(7))
                .andExpect(jsonPath("$.resumo.totalCartola").value(10))
                .andExpect(jsonPath("$.resumo.vinculados").value(7))
                .andExpect(jsonPath("$.resumo.automaticos").value(7))
                .andExpect(jsonPath("$.resumo.pendentes").value(3))
                .andExpect(jsonPath("$.resumo.percentualCartola").value(70.0))
                .andExpect(jsonPath("$.resumo.atletasCatalogo").value(11))
                .andExpect(jsonPath("$.resumo.atletasCatalogoVinculados").value(7));

        AtletaCartola2026 doArquivo = arquivo.findById(1001L).orElseThrow();
        assertThat(doArquivo.getAtleta().getId()).isEqualTo(pedro.getId());
        assertThat(doArquivo.getVinculo()).isEqualTo(TipoVinculo.AUTOMATICO);
        assertThat(doArquivo.getPreco()).isEqualByComparingTo(new BigDecimal("18.50"));
        assertThat(doArquivo.getMedia()).isEqualByComparingTo(new BigDecimal("7.12"));
        assertThat(doArquivo.getJogos()).isEqualTo(30);
        assertThat(doArquivo.getScouts()).containsEntry("G", 18).containsEntry("FC", 12).hasSize(20);
        assertThat(mapeamentos.findByEntidadeAndProvedorAndIdExterno(Entidade.ATLETA, Provedor.CARTOLA, "1001"))
                .get().extracting(m -> m.getIdInterno()).isEqualTo(pedro.getId());
        assertThat(mapeamentos.findByEntidadeAndProvedorAndIdExterno(Entidade.CLUBE, Provedor.CARTOLA, "293"))
                .isPresent();

        // A posição vem do Cartola: a API-Football só diz "Defender".
        assertThat(atletas.findById(ayrton.getId()).orElseThrow().getPosicao().getCodigo()).isEqualTo("LAT");
        // Inicial + sobrenome ("A. Rossi") casa com o nome completo do Cartola.
        assertThat(arquivo.findById(1004L).orElseThrow().getAtleta().getId()).isEqualTo(rossi.getId());
    }

    @Test
    void reimportarEIdempotenteEPreservaOsVinculos() throws Exception {
        mvc.perform(post(BASE + "/importacao").with(csrf())).andExpect(status().isOk());
        mvc.perform(put(BASE + "/atletas/2002/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"atletaId\": " + vitor1.getId() + "}"))
                .andExpect(status().isOk());
        long mapeamentosAntes = mapeamentos.count();

        mvc.perform(post(BASE + "/importacao").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletasLidos").value(10))
                .andExpect(jsonPath("$.novos").value(0))
                .andExpect(jsonPath("$.atualizados").value(10))
                .andExpect(jsonPath("$.clubesVinculadosAgora").value(0))
                .andExpect(jsonPath("$.atletasVinculadosAgora").value(0))
                .andExpect(jsonPath("$.resumo.vinculados").value(8))
                .andExpect(jsonPath("$.resumo.manuais").value(1));

        assertThat(arquivo.count()).isEqualTo(10);
        assertThat(mapeamentos.count()).isEqualTo(mapeamentosAntes);
        assertThat(arquivo.findById(2002L).orElseThrow().getVinculo()).isEqualTo(TipoVinculo.MANUAL);
    }

    @Test
    void relatorioListaPendentesComMotivoEAtletasDoCatalogoSemVinculo() throws Exception {
        mvc.perform(post(BASE + "/importacao").with(csrf())).andExpect(status().isOk());

        mvc.perform(get(BASE + "/vinculos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.pendentes").value(3))
                .andExpect(jsonPath("$.pendentesCartola[*].cartolaId", contains(1005, 2002, 5001)))
                .andExpect(jsonPath("$.pendentesCartola[0].posicao").value("TEC"))
                .andExpect(jsonPath("$.pendentesCartola[0].motivo").value("SEM_CORRESPONDENTE"))
                .andExpect(jsonPath("$.pendentesCartola[2].motivo").value("CLUBE_SEM_VINCULO"))
                .andExpect(jsonPath("$.catalogoSemVinculo[*].apelido",
                        containsInAnyOrder("Bruno Henrique", "Vitor", "Vitor", "Cano")))
                .andExpect(jsonPath("$.clubes", hasSize(5)))
                .andExpect(jsonPath("$.clubes[?(@.abreviacao == 'CAP')].clubeNome").value("Atletico Paranaense"))
                .andExpect(jsonPath("$.clubes[?(@.abreviacao == 'RBB')].clubeNome").value("RB Bragantino"))
                .andExpect(jsonPath("$.clubes[?(@.abreviacao == 'FLA')].vinculados").value(4))
                .andExpect(jsonPath("$.clubes[?(@.abreviacao == 'FLU')].clubeId").value(contains(nullValue())));
    }

    @Test
    void vinculoManualDeAtletaCorrigeAPosicaoERecusaAtletaJaVinculado() throws Exception {
        mvc.perform(post(BASE + "/importacao").with(csrf())).andExpect(status().isOk());

        mvc.perform(put(BASE + "/atletas/2002/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"atletaId\": " + vitor1.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletaId").value(vitor1.getId()))
                .andExpect(jsonPath("$.vinculo").value("MANUAL"));
        assertThat(mapeamentos.findByEntidadeAndProvedorAndIdExterno(Entidade.ATLETA, Provedor.CARTOLA, "2002"))
                .isPresent();

        // Pedro já está vinculado ao 1001.
        mvc.perform(put(BASE + "/atletas/1005/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"atletaId\": " + pedro.getId() + "}"))
                .andExpect(status().isConflict());
        mvc.perform(put(BASE + "/atletas/999999/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"atletaId\": " + pedro.getId() + "}"))
                .andExpect(status().isNotFound());
        mvc.perform(put(BASE + "/atletas/1005/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Desfazer e refazer em outro atleta.
        mvc.perform(delete(BASE + "/atletas/1001/vinculo").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletaId").doesNotExist());
        assertThat(mapeamentos.findByEntidadeAndProvedorAndIdExterno(Entidade.ATLETA, Provedor.CARTOLA, "1001"))
                .isEmpty();
        mvc.perform(put(BASE + "/atletas/1005/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"atletaId\": " + pedro.getId() + "}"))
                .andExpect(status().isOk());
        assertThat(atletas.findById(pedro.getId()).orElseThrow().getPosicao().getCodigo()).isEqualTo("TEC");
    }

    @Test
    void vinculoManualDeClubeLiberaOVinculoAutomaticoDosAtletas() throws Exception {
        mvc.perform(post(BASE + "/importacao").with(csrf())).andExpect(status().isOk());

        mvc.perform(put(BASE + "/clubes/266/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clubeId\": " + tricolor.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.abreviacao").value("FLU"))
                .andExpect(jsonPath("$.clubeNome").value("Tricolor Carioca"))
                .andExpect(jsonPath("$.atletas").value(1));

        mvc.perform(post(BASE + "/vinculos/automatico").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletasVinculadosAgora").value(1))
                .andExpect(jsonPath("$.resumo.vinculados").value(8));
        assertThat(arquivo.findById(5001L).orElseThrow().getAtleta().getId()).isEqualTo(cano.getId());

        mvc.perform(put(BASE + "/clubes/999/vinculo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clubeId\": " + tricolor.getId() + "}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void importaCsvsEnviados() throws Exception {
        MockMultipartFile clubesCsv = new MockMultipartFile("clubes", "clubes.csv", "text/csv",
                Files.readAllBytes(AMOSTRA.resolve("clubes.csv")));
        MockMultipartFile atletasCsv = new MockMultipartFile("atletas", "atletas_fim_temporada.csv", "text/csv",
                Files.readAllBytes(AMOSTRA.resolve("atletas_fim_temporada.csv")));

        mvc.perform(multipart(BASE + "/importacao").file(clubesCsv).file(atletasCsv).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletasLidos").value(10))
                .andExpect(jsonPath("$.atletasVinculadosAgora").value(7));
    }

    @Test
    void csvSemColunaObrigatoriaResponde400() throws Exception {
        MockMultipartFile clubesCsv = new MockMultipartFile("clubes", "clubes.csv", "text/csv",
                Files.readAllBytes(AMOSTRA.resolve("clubes.csv")));
        MockMultipartFile atletasCsv = new MockMultipartFile("atletas", "atletas.csv", "text/csv",
                "atleta_id,apelido\n1,Fulano\n".getBytes());

        mvc.perform(multipart(BASE + "/importacao").file(clubesCsv).file(atletasCsv).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("colunas ausentes")));
        assertThat(arquivo.count()).isZero();
    }

    @Test
    void usuarioComumRecebe403() throws Exception {
        var comum = user("fulano").roles("USER");
        mvc.perform(post(BASE + "/importacao").with(csrf()).with(comum)).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/vinculos/automatico").with(csrf()).with(comum)).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/vinculos").with(comum)).andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/atletas/1001/vinculo").with(csrf()).with(comum)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"atletaId\": 1}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/clubes/262/vinculo").with(csrf()).with(comum)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clubeId\": 1}"))
                .andExpect(status().isForbidden());
        assertThat(arquivo.count()).isZero();
    }
}
