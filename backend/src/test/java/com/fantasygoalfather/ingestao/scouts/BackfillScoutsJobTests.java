package com.fantasygoalfather.ingestao.scouts;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResumoLote;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.Situacao;
import com.fantasygoalfather.observabilidade.MonitorJobs;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Job do backfill de scouts: agenda no monitor (#12) e orçamento diário somado entre execuções. */
class BackfillScoutsJobTests {

    private final IngestaoScoutsService ingestao = mock(IngestaoScoutsService.class);
    private final MonitorJobs monitor = mock(MonitorJobs.class);

    @BeforeEach
    void monitorExecutaATarefa() {
        doAnswer(inv -> {
            Supplier<?> tarefa = inv.getArgument(2);
            return tarefa.get();
        }).when(monitor).executarComResultado(anyString(), isNull(), any());
    }

    @Test
    void registraAAgendaSoComOCronLigado() {
        new BackfillScoutsJob(ingestao, monitor, props("0 30 3 * * *", 80));
        verify(monitor).registrarAgenda(BackfillScoutsJob.NOME, BackfillScoutsJob.INTERVALO_MAXIMO);
    }

    @Test
    void desligadoPorPadrao() {
        new BackfillScoutsJob(ingestao, monitor, props("-", 80));
        verify(monitor, never()).registrarAgenda(anyString(), any());
    }

    @Test
    void oOrcamentoDoDiaESomadoEntreExecucoes() {
        when(ingestao.backfill(80)).thenReturn(resumo(Situacao.ADIADA, 50));
        when(ingestao.backfill(30)).thenReturn(resumo(Situacao.ADIADA, 30));
        when(ingestao.backfill(0)).thenReturn(resumo(Situacao.ADIADA, 0));
        BackfillScoutsJob job = new BackfillScoutsJob(ingestao, monitor, props("-", 80));

        job.executar();
        job.executar();
        job.executar();

        verify(ingestao).backfill(80);
        verify(ingestao).backfill(30);
        verify(ingestao).backfill(0);
        verify(monitor, times(3)).executarComResultado(eq(BackfillScoutsJob.NOME), isNull(),
                any());
    }

    @Test
    void falhaViraFalhaDoJob() {
        when(ingestao.backfill(anyInt())).thenReturn(resumo(Situacao.FALHOU, 0));
        BackfillScoutsJob job = new BackfillScoutsJob(ingestao, monitor, props("-", 80));

        assertThatThrownBy(job::rodar).isInstanceOf(BackfillScoutsJob.BackfillFalhouException.class);
        // Pelo agendador, a exceção é engolida (o monitor já registrou e alertou).
        job.executar();
    }

    private static ScoutsProperties props(String cron, int orcamento) {
        return new ScoutsProperties(Duration.ofHours(4), Duration.ofHours(24),
                new ScoutsProperties.Backfill(cron, orcamento));
    }

    private static ResumoLote resumo(Situacao situacao, int requisicoes) {
        return new ResumoLote("backfill", 2024, null, situacao, Instant.now(), Instant.now(), requisicoes, List.of(),
                situacao == Situacao.FALHOU ? "erro" : null);
    }
}
