package com.fantasygoalfather.regras;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Leitura das regras por qualquer usuário e edição restrita ao ADMIN. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class RegrasControllerTests {

    private static final String CONFIG_VALIDA = """
            {"multiplicadorCapitao": 2.0, "cartoletasIniciais": 120.00, "minutosMinimosSg": 60,
             "minutosFechamentoMercado": 5, "partidaForaDaJanela": "VALIDA", "bloquearIndisponivel": true}
            """;

    private static final String SCOUT_GOL = """
            {"descricao": "Gol", "peso": 9.5, "posicoes": ["gol", "LAT", "ZAG", "MEI", "ATA"]}
            """;

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser
    void usuarioLeRegrasComConfigScoutsEEsquemas() throws Exception {
        mvc.perform(get("/api/regras"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temporada").value(2027))
                .andExpect(jsonPath("$.config.multiplicadorCapitao").value(1.5))
                .andExpect(jsonPath("$.config.cartoletasIniciais").value(100.0))
                .andExpect(jsonPath("$.config.bloquearIndisponivel").value(false))
                .andExpect(jsonPath("$.config.valorizacao.k").value(0.22))
                .andExpect(jsonPath("$.config.valorizacao.limiar").value(0.52))
                .andExpect(jsonPath("$.config.valorizacao.rodadasIniciais").value(3))
                .andExpect(jsonPath("$.config.valorizacao.janelaMedia").value(3))
                .andExpect(jsonPath("$.config.valorizacao.pesoMedia").value(0.5))
                .andExpect(jsonPath("$.config.valorizacao.variacaoMaxima").value(4.5))
                .andExpect(jsonPath("$.config.valorizacao.precoMinimo").value(1.0))
                .andExpect(jsonPath("$.scouts", hasSize(20)))
                .andExpect(jsonPath("$.scouts[0].codigo").value("G"))
                .andExpect(jsonPath("$.scouts[0].peso").value(8.0))
                .andExpect(jsonPath("$.esquemas", hasSize(7)))
                .andExpect(jsonPath("$.esquemas[1].codigo").value("3-5-2"))
                .andExpect(jsonPath("$.esquemas[1].vagas.LAT").value(0))
                .andExpect(jsonPath("$.esquemas[1].vagas.MEI").value(5));
    }

    @Test
    void anonimoNaoLeRegras() throws Exception {
        mvc.perform(get("/api/regras").with(anonymous())).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void usuarioComumRecebe403NaEdicao() throws Exception {
        mvc.perform(put("/api/admin/regras/config").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CONFIG_VALIDA))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/regras/scouts/G").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(SCOUT_GOL))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminAlteraConfigEAMudancaValeNaLeitura() throws Exception {
        mvc.perform(put("/api/admin/regras/config").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CONFIG_VALIDA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.multiplicadorCapitao").value(2.0));

        mvc.perform(get("/api/regras"))
                .andExpect(jsonPath("$.config.multiplicadorCapitao").value(2.0))
                .andExpect(jsonPath("$.config.cartoletasIniciais").value(120.0))
                .andExpect(jsonPath("$.config.minutosMinimosSg").value(60))
                .andExpect(jsonPath("$.config.minutosFechamentoMercado").value(5))
                .andExpect(jsonPath("$.config.partidaForaDaJanela").value("VALIDA"))
                .andExpect(jsonPath("$.config.bloquearIndisponivel").value(true))
                // Omitido no corpo: mantém o valor atual.
                .andExpect(jsonPath("$.config.amarelosParaSuspensao").value(3))
                .andExpect(jsonPath("$.config.valorizacao.k").value(0.22));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminAlteraAValorizacaoEOsCamposOmitidosFicamComoEstao() throws Exception {
        atualizarValorizacao("{\"k\": 0.3, \"pesoMedia\": 1, \"precoMinimo\": 0.75}").andExpect(status().isOk());

        mvc.perform(get("/api/regras"))
                .andExpect(jsonPath("$.config.valorizacao.k").value(0.3))
                .andExpect(jsonPath("$.config.valorizacao.pesoMedia").value(1))
                .andExpect(jsonPath("$.config.valorizacao.precoMinimo").value(0.75))
                .andExpect(jsonPath("$.config.valorizacao.limiar").value(0.52))
                .andExpect(jsonPath("$.config.valorizacao.janelaMedia").value(3));

        for (String invalida : new String[] {"{\"k\": -0.1}", "{\"limiar\": -1}", "{\"rodadasIniciais\": -1}",
                "{\"janelaMedia\": 0}", "{\"pesoMedia\": 1.5}", "{\"variacaoMaxima\": -1}", "{\"precoMinimo\": -1}"}) {
            atualizarValorizacao(invalida).andExpect(status().isBadRequest());
        }
    }

    private ResultActions atualizarValorizacao(String valorizacao) throws Exception {
        String corpo = CONFIG_VALIDA.replace("\"bloquearIndisponivel\": true",
                "\"bloquearIndisponivel\": true, \"valorizacao\": " + valorizacao);
        return mvc.perform(put("/api/admin/regras/config").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminAlteraPesoDeScoutEAMudancaValeNaLeitura() throws Exception {
        mvc.perform(put("/api/admin/regras/scouts/g").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(SCOUT_GOL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("G"))
                .andExpect(jsonPath("$.peso").value(9.5))
                .andExpect(jsonPath("$.posicoes", contains("GOL", "LAT", "ZAG", "MEI", "ATA")));

        mvc.perform(get("/api/regras")).andExpect(jsonPath("$.scouts[0].peso").value(9.5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void scoutInexistenteResponde404() throws Exception {
        mvc.perform(put("/api/admin/regras/scouts/XX").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(SCOUT_GOL))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void posicaoInvalidaResponde400() throws Exception {
        String corpo = """
                {"descricao": "Gol", "peso": 8.0, "posicoes": ["GOL", "PONTA"]}
                """;
        mvc.perform(put("/api/admin/regras/scouts/G").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void configIncompletaOuForaDosLimitesResponde400() throws Exception {
        String semCampos = """
                {"multiplicadorCapitao": 1.5}
                """;
        mvc.perform(put("/api/admin/regras/config").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(semCampos))
                .andExpect(status().isBadRequest());

        String multiplicadorZero = CONFIG_VALIDA.replace("2.0", "0");
        mvc.perform(put("/api/admin/regras/config").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(multiplicadorZero))
                .andExpect(status().isBadRequest());
    }
}
