package com.fantasygoalfather.rodada;

import com.fantasygoalfather.observabilidade.MonitorJobs;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Jobs do ciclo da rodada, os dois no {@link MonitorJobs} e sob a trava {@value CicloRodadaService#TRAVA} do
 * ShedLock (uma instância por vez). Desligados com {@code app.ciclo.jobs-habilitados=false} (testes).
 * <ul>
 *   <li><b>{@value #FECHAMENTO}</b> (a cada {@code app.ciclo.intervalo-fechamento}, padrão 1 min): fecha o
 *   mercado e inicia a apuração no horário. Só consulta o banco e só vira execução registrada quando há uma
 *   transição vencida.</li>
 *   <li><b>{@value #APURACAO}</b> (a cada {@code app.ciclo.intervalo-apuracao}, padrão 15 min): o ciclo inteiro,
 *   incluindo apuração, consolidação e abertura da rodada seguinte. Fora das rodadas não faz nada além de
 *   consultar o banco; fica na agenda do monitor (alerta se passar {@link #agendaApuracao} sem rodar).</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "app.ciclo.jobs-habilitados", havingValue = "true", matchIfMissing = true)
class CicloRodadaJobs {

    static final String FECHAMENTO = "ciclo-fechamento";
    static final String APURACAO = "ciclo-apuracao";

    private static final Logger log = LoggerFactory.getLogger(CicloRodadaJobs.class);

    private final CicloRodadaService ciclo;
    private final MonitorJobs monitor;

    CicloRodadaJobs(CicloRodadaService ciclo, MonitorJobs monitor, CicloProperties props) {
        this.ciclo = ciclo;
        this.monitor = monitor;
        monitor.registrarAgenda(APURACAO, agendaApuracao(props.intervaloApuracao()));
    }

    /** Folga do alerta de "não rodou": 4 intervalos, no mínimo 1 h. */
    static Duration agendaApuracao(Duration intervalo) {
        Duration quatro = intervalo.multipliedBy(4);
        return quatro.compareTo(Duration.ofHours(1)) < 0 ? Duration.ofHours(1) : quatro;
    }

    @Scheduled(initialDelayString = "${app.ciclo.atraso-inicial:1m}",
            fixedDelayString = "${app.ciclo.intervalo-fechamento:1m}")
    void fechamento() {
        try {
            if (ciclo.haTransicaoVencida()) {
                monitor.executarComResultado(FECHAMENTO, null, () -> ciclo.avancar(false));
            }
        } catch (RuntimeException e) {
            // Já registrada e alertada pelo MonitorJobs (ou falha ao consultar o banco): tenta de novo no próximo.
            log.debug("Job {} falhou", FECHAMENTO, e);
        }
    }

    @Scheduled(initialDelayString = "${app.ciclo.atraso-inicial:1m}",
            fixedDelayString = "${app.ciclo.intervalo-apuracao:15m}")
    void apuracao() {
        try {
            monitor.executarComResultado(APURACAO, null, () -> ciclo.avancar(true));
        } catch (RuntimeException e) {
            log.debug("Job {} falhou", APURACAO, e);
        }
    }
}
