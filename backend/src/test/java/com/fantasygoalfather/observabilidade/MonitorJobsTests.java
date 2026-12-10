package com.fantasygoalfather.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fantasygoalfather.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Execução monitorada de jobs: registro, MDC, alerta na falha e aviso de job que não rodou no horário. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class MonitorJobsTests {

    @MockitoBean
    private Alertas alertas;

    @Autowired
    private MonitorJobs monitor;

    @Autowired
    private VerificadorAgenda verificadorAgenda;

    @Autowired
    private ExecucaoJobRepository execucoes;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void limpar() {
        jdbc.sql("DELETE FROM execucao_job").update();
        jdbc.sql("DELETE FROM alerta_enviado").update();
        clearInvocations(alertas);
    }

    @Test
    void jobComSucessoFicaRegistradoComDuracaoESemAlerta() {
        Map<String, String> mdcDentro = new HashMap<>();

        monitor.executar("job-ok", 5, () -> mdcDentro.putAll(MDC.getCopyOfContextMap()));

        ExecucaoJob execucao = execucoes.findFirstByJobOrderByInicioDescIdDesc("job-ok").orElseThrow();
        assertThat(execucao.getStatus()).isEqualTo(ExecucaoJob.Status.SUCESSO);
        assertThat(execucao.getRodada()).isEqualTo(5);
        assertThat(execucao.getFim()).isNotNull();
        assertThat(execucao.getDuracaoMs()).isNotNegative();
        assertThat(execucao.getErro()).isNull();
        assertThat(mdcDentro)
                .containsEntry("job", "job-ok")
                .containsEntry("rodada", "5")
                .containsEntry("execucao", execucao.getId().toString());
        assertThat(MDC.get("job")).isNull();
        verify(alertas, never()).enviar(anyString());
    }

    @Test
    void jobQueFalhaEhRegistradoAlertaNaHoraERelancaAExcecao() {
        MDC.put("requisicao", "abc");

        assertThatThrownBy(() -> monitor.executar("job-quebrado", () -> {
                    throw new IllegalStateException("API fora do ar");
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("API fora do ar");

        ExecucaoJob execucao = execucoes.findFirstByJobOrderByInicioDescIdDesc("job-quebrado").orElseThrow();
        assertThat(execucao.getStatus()).isEqualTo(ExecucaoJob.Status.FALHA);
        assertThat(execucao.getErro()).isEqualTo("IllegalStateException: API fora do ar");
        assertThat(execucao.getFim()).isNotNull();
        verify(alertas).enviar(contains("Falha no job job-quebrado"));
        verify(alertas).enviar(contains("API fora do ar"));
        // O MDC de quem chamou volta ao que era.
        assertThat(MDC.getCopyOfContextMap()).containsExactly(Map.entry("requisicao", "abc"));
        MDC.clear();
    }

    @Test
    void executarComResultadoDevolveOValor() {
        assertThat(monitor.executarComResultado("job-valor", null, () -> 42)).isEqualTo(42);
    }

    @Test
    void jobAtrasadoGeraUmAlertaPorAtraso() {
        monitor.registrarAgenda("job-diario", Duration.ofHours(26));
        execucoes.save(new ExecucaoJob("job-diario", null, OffsetDateTime.now().minusHours(30)));

        assertThat(verificadorAgenda.verificar()).contains("job-diario");
        verify(alertas).enviar(contains("Job job-diario não rodou no horário"));

        // A verificação seguinte não repete o alerta do mesmo atraso.
        clearInvocations(alertas);
        assertThat(verificadorAgenda.verificar()).contains("job-diario");
        verify(alertas, never()).enviar(contains("job-diario"));

        // O job volta a rodar: deixa de estar atrasado.
        monitor.executar("job-diario", () -> {});
        assertThat(verificadorAgenda.verificar()).doesNotContain("job-diario");
        verify(alertas, never()).enviar(contains("job-diario"));
    }

    @Test
    void jobNoHorarioNaoGeraAlerta() {
        monitor.registrarAgenda("job-em-dia", Duration.ofHours(1));
        monitor.executar("job-em-dia", () -> {});

        assertThat(verificadorAgenda.verificar()).doesNotContain("job-em-dia");
        verify(alertas, never()).enviar(contains("job-em-dia"));
    }

    @Test
    void jobQueNuncaRodouContaAPartirDaSubida() {
        monitor.registrarAgenda("job-nunca", Duration.ofHours(1));

        assertThat(verificadorAgenda.verificar()).doesNotContain("job-nunca");
        assertThat(verificadorAgenda.verificar(Instant.now().plus(Duration.ofHours(2)))).contains("job-nunca");
        verify(alertas).enviar(contains("Job job-nunca não rodou no horário"));
    }
}
