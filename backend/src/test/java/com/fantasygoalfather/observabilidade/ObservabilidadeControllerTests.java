package com.fantasygoalfather.observabilidade;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Painel do ADMIN (sem guarda de cota no contexto) e alerta de erro 500 na API. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ObservabilidadeControllerTests.Quebrado.class})
@ActiveProfiles("test")
class ObservabilidadeControllerTests {

    @MockitoBean
    private Alertas alertas;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MonitorJobs monitor;

    @Autowired
    private VerificadorCota cota;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void limpar() {
        jdbc.sql("DELETE FROM execucao_job").update();
        jdbc.sql("DELETE FROM alerta_enviado").update();
        clearInvocations(alertas);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminVeJobsExecucoesECotaDaGuarda() throws Exception {
        monitor.registrarAgenda("painel-agendado", Duration.ofHours(26));
        monitor.executar("painel-avulso", 3, () -> {});

        mvc.perform(get("/api/admin/observabilidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobs[?(@.job == 'painel-agendado')].intervaloMaximo").value("PT26H"))
                .andExpect(jsonPath("$.jobs[?(@.job == 'painel-agendado')].atrasado").value(false))
                .andExpect(jsonPath("$.jobs[?(@.job == 'painel-avulso')].ultimaExecucao.status").value("SUCESSO"))
                .andExpect(jsonPath("$.ultimasExecucoes[0].job").value("painel-avulso"))
                .andExpect(jsonPath("$.ultimasExecucoes[0].rodada").value(3))
                .andExpect(jsonPath("$.cota.limiteDiario").value(100))
                .andExpect(jsonPath("$.cota.percentualAlerta").value(80))
                .andExpect(jsonPath("$.alertas.discord").value(false))
                .andExpect(jsonPath("$.alertas.telegram").value(false))
                .andExpect(jsonPath("$.jobs[*].job", hasItem("painel-avulso")));
    }

    @Test
    void aCotaVemDaGuardaDaIngestaoESemConsumoNaoAlerta() {
        // O QuotaGuard (#13) é o ConsumoCota do app: a verificação lê o limite do plano e não alerta sem consumo.
        org.assertj.core.api.Assertions.assertThat(cota.verificar()).isFalse();
        org.assertj.core.api.Assertions.assertThat(cota.situacao())
                .hasValueSatisfying(s -> org.assertj.core.api.Assertions.assertThat(s.limiteDiario()).isEqualTo(100));
    }

    @Test
    @WithMockUser
    void usuarioComumNaoVeOPainel() throws Exception {
        mvc.perform(get("/api/admin/observabilidade")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void erroNaoTratadoNaApiGeraUmAlertaPorHora() throws Exception {
        mvc.perform(get("/api/teste-observabilidade/quebra")).andExpect(status().isInternalServerError());
        mvc.perform(get("/api/teste-observabilidade/quebra")).andExpect(status().isInternalServerError());

        verify(alertas, times(1)).enviar(anyString());
        verify(alertas).enviar(contains("Erro não tratado na API (GET /api/teste-observabilidade/quebra)"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class Quebrado {

        @GetMapping("/api/teste-observabilidade/quebra")
        String quebra() {
            throw new IllegalStateException("bug simulado");
        }
    }
}
