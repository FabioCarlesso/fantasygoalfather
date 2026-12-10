package com.fantasygoalfather.ingestao.scouts;

import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResumoLote;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.Situacao;
import com.fantasygoalfather.observabilidade.MonitorJobs;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Backfill dos scouts da temporada configurada em segundo plano (docs/API-FOOTBALL.md: 80 req/dia com
 * reserva de 20). Desligado por padrão: ligue com {@code app.api-football.scouts.backfill.cron}
 * ({@code API_FOOTBALL_BACKFILL_CRON}), por exemplo uma vez por dia.
 *
 * <p>Roda dentro do {@link MonitorJobs} (agenda registrada só com o cron ligado). Cada execução processa as
 * partidas encerradas ainda não ingeridas, da mais antiga para a mais nova, e para ao gastar o orçamento do
 * dia ({@code orcamento-diario}, somado entre as execuções do mesmo dia UTC enquanto o app está no ar) ou ao
 * atingir a reserva da cota (prioridade BACKFILL). Adiar é o esperado, não é falha nem gera alerta.
 */
@Component
class BackfillScoutsJob {

    static final String NOME = "backfill-scouts";
    /** Job diário com folga de 2 h. */
    static final Duration INTERVALO_MAXIMO = Duration.ofHours(26);

    private static final Logger log = LoggerFactory.getLogger(BackfillScoutsJob.class);

    private final IngestaoScoutsService ingestao;
    private final MonitorJobs monitor;
    private final int orcamentoDiario;
    private LocalDate dia;
    private int gastasNoDia;

    BackfillScoutsJob(IngestaoScoutsService ingestao, MonitorJobs monitor, ScoutsProperties props) {
        this.ingestao = ingestao;
        this.monitor = monitor;
        this.orcamentoDiario = props.backfill().orcamentoDiario();
        if (props.backfill().ligado()) {
            monitor.registrarAgenda(NOME, INTERVALO_MAXIMO);
        }
    }

    @Scheduled(cron = "${app.api-football.scouts.backfill.cron:-}", zone = "America/Sao_Paulo")
    void executar() {
        try {
            monitor.executarComResultado(NOME, null, this::rodar);
        } catch (BackfillFalhouException e) {
            // Já registrada e alertada pelo MonitorJobs.
            log.debug("Backfill de scouts falhou", e);
        }
    }

    synchronized ResumoLote rodar() {
        LocalDate hoje = LocalDate.now(ZoneOffset.UTC);
        if (!hoje.equals(dia)) {
            dia = hoje;
            gastasNoDia = 0;
        }
        int restante = Math.max(0, orcamentoDiario - gastasNoDia);
        ResumoLote resumo = ingestao.backfill(restante);
        gastasNoDia += resumo.requisicoes();
        if (resumo.situacao() == Situacao.FALHOU) {
            throw new BackfillFalhouException(resumo.mensagem());
        }
        log.info("Backfill de scouts: {} ({} partidas, {} requisições; {}/{} do orçamento de hoje)",
                resumo.situacao(), resumo.partidas().size(), resumo.requisicoes(), gastasNoDia, orcamentoDiario);
        return resumo;
    }

    static class BackfillFalhouException extends RuntimeException {
        BackfillFalhouException(String mensagem) {
            super(mensagem);
        }
    }
}
