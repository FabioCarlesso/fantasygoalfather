package com.fantasygoalfather.observabilidade;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Liga o agendamento ({@code @Scheduled}) e as propriedades de observabilidade. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties({AlertasProperties.class, ObservabilidadeProperties.class})
class ObservabilidadeConfig {

    /**
     * Verificações periódicas de agenda dos jobs e da cota, a cada 5 min (alerta bem antes de 5 min do problema
     * aparecer). Desligue com {@code app.observabilidade.verificacoes-habilitadas=false} (perfil de testes).
     */
    @Component
    @ConditionalOnProperty(name = "app.observabilidade.verificacoes-habilitadas", havingValue = "true", matchIfMissing = true)
    static class VerificacoesAgendadas {

        private static final Logger log = LoggerFactory.getLogger(VerificacoesAgendadas.class);

        private final VerificadorAgenda agenda;
        private final VerificadorCota cota;

        VerificacoesAgendadas(VerificadorAgenda agenda, VerificadorCota cota) {
            this.agenda = agenda;
            this.cota = cota;
        }

        @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
        void verificar() {
            try {
                agenda.verificar();
            } catch (RuntimeException e) {
                log.error("Falha ao verificar a agenda dos jobs", e);
            }
            try {
                cota.verificar();
            } catch (RuntimeException e) {
                log.error("Falha ao verificar a cota da API-Football", e);
            }
        }
    }
}
