package com.fantasygoalfather.ingestao;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fantasygoalfather.ingestao.SincronizacaoService.Resumo;
import com.fantasygoalfather.ingestao.SincronizacaoService.Situacao;
import com.fantasygoalfather.observabilidade.AlertasUnicos;
import com.fantasygoalfather.observabilidade.MonitorJobs;
import java.time.Instant;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Ligação da sincronização diária (#13) com o monitor de jobs e os alertas (#12). */
class SincronizacaoJobTests {

    private final SincronizacaoService sincronizacao = mock(SincronizacaoService.class);
    private final MonitorJobs monitor = mock(MonitorJobs.class);
    private final AlertasUnicos alertas = mock(AlertasUnicos.class);

    @BeforeEach
    void monitorExecutaATarefa() {
        doAnswer(inv -> {
            Supplier<?> tarefa = inv.getArgument(2);
            return tarefa.get();
        }).when(monitor).executarComResultado(anyString(), isNull(), any());
    }

    @Test
    void registraAAgendaQuandoOAgendamentoEstaLigado() {
        new SincronizacaoJob(sincronizacao, monitor, alertas, "0 0 6 * * *");

        verify(monitor).registrarAgenda(SincronizacaoJob.NOME, SincronizacaoJob.INTERVALO_MAXIMO);
    }

    @Test
    void naoRegistraAAgendaComOAgendamentoDesligado() {
        new SincronizacaoJob(sincronizacao, monitor, alertas, "-");

        verify(monitor, never()).registrarAgenda(anyString(), any());
    }

    @Test
    void falhaDaSincronizacaoViraFalhaDoJobNoMonitor() {
        when(sincronizacao.sincronizar()).thenReturn(resumo(Situacao.FALHOU, "HTTP 500"));
        SincronizacaoJob job = new SincronizacaoJob(sincronizacao, monitor, alertas, "-");

        // O job engole a exceção (o monitor já registrou e alertou)...
        job.executar();
        verify(monitor).executarComResultado(eq(SincronizacaoJob.NOME), isNull(), any());

        // ...mas a tarefa entregue ao monitor falha, para ele registrar FALHA e alertar.
        assertThatThrownBy(() -> capturarTarefa(job).get())
                .isInstanceOf(SincronizacaoJob.SincronizacaoFalhouException.class)
                .hasMessage("HTTP 500");
        verifyNoInteractions(alertas);
    }

    @Test
    void adiadaPorCotaAvisaUmaVezSemFalhar() {
        when(sincronizacao.sincronizar()).thenReturn(resumo(Situacao.ADIADA, "reserva atingida"));
        SincronizacaoJob job = new SincronizacaoJob(sincronizacao, monitor, alertas, "-");

        job.executar();

        verify(alertas).enviarUmaVez(startsWith("sync-api-football:adiada:"), contains("reserva atingida"));
    }

    @Test
    void concluidaNaoAlerta() {
        when(sincronizacao.sincronizar()).thenReturn(resumo(Situacao.CONCLUIDA, null));
        SincronizacaoJob job = new SincronizacaoJob(sincronizacao, monitor, alertas, "-");

        job.executar();

        verifyNoInteractions(alertas);
    }

    /** Captura a tarefa que o job entrega ao monitor, para executá-la fora dele. */
    private Supplier<?> capturarTarefa(SincronizacaoJob job) {
        Supplier<?>[] capturada = new Supplier<?>[1];
        doAnswer(inv -> {
            capturada[0] = inv.getArgument(2);
            return null;
        }).when(monitor).executarComResultado(anyString(), isNull(), any());
        job.executar();
        return capturada[0];
    }

    private static Resumo resumo(Situacao situacao, String mensagem) {
        return new Resumo(2024, situacao, Instant.now(), Instant.now(), 0, 0, 0, 3, mensagem);
    }
}
