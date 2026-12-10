package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.observabilidade.AlertasUnicos;
import com.fantasygoalfather.observabilidade.MonitorJobs;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sincronização diária com a API-Football. Horário em {@code app.api-football.sincronizacao.cron}
 * (fuso de Brasília); {@code "-"} desliga o agendamento (testes).
 *
 * <p>Roda dentro do {@link MonitorJobs} (#12): cada execução fica registrada, uma falha gera alerta na hora e,
 * com o agendamento ligado, o job entra na agenda ("não rodou no horário" depois de {@link #INTERVALO_MAXIMO}).
 * Adiar por cota não é falha, mas avisa uma vez por dia.
 */
@Component
class SincronizacaoJob {

    static final String NOME = "sync-api-football";
    /** Job diário com folga de 2 h. */
    static final Duration INTERVALO_MAXIMO = Duration.ofHours(26);

    private static final Logger log = LoggerFactory.getLogger(SincronizacaoJob.class);

    private final SincronizacaoService sincronizacao;
    private final MonitorJobs monitor;
    private final AlertasUnicos alertas;

    SincronizacaoJob(SincronizacaoService sincronizacao, MonitorJobs monitor, AlertasUnicos alertas,
            @Value("${app.api-football.sincronizacao.cron:0 0 6 * * *}") String cron) {
        this.sincronizacao = sincronizacao;
        this.monitor = monitor;
        this.alertas = alertas;
        if (!"-".equals(cron)) {
            monitor.registrarAgenda(NOME, INTERVALO_MAXIMO);
        }
    }

    @Scheduled(cron = "${app.api-football.sincronizacao.cron:0 0 6 * * *}", zone = "America/Sao_Paulo")
    void executar() {
        try {
            monitor.executarComResultado(NOME, null, this::sincronizarOuFalhar);
        } catch (SincronizacaoFalhouException e) {
            // Já registrada e alertada pelo MonitorJobs; não precisa do stack trace do agendador.
            log.debug("Sincronização falhou", e);
        }
    }

    private SincronizacaoService.Resumo sincronizarOuFalhar() {
        SincronizacaoService.Resumo resumo = sincronizacao.sincronizar();
        switch (resumo.situacao()) {
            case FALHOU -> throw new SincronizacaoFalhouException(resumo.mensagem());
            case ADIADA -> alertas.enviarUmaVez(NOME + ":adiada:" + LocalDate.now(ZoneOffset.UTC),
                    "Sincronização com a API-Football adiada por cota (" + resumo.requisicoes()
                            + " requisições nesta execução): " + resumo.mensagem());
            default -> {
                // CONCLUIDA ou IGNORADA (outra execução em andamento): nada a fazer.
            }
        }
        return resumo;
    }

    static class SincronizacaoFalhouException extends RuntimeException {
        SincronizacaoFalhouException(String mensagem) {
            super(mensagem);
        }
    }
}
