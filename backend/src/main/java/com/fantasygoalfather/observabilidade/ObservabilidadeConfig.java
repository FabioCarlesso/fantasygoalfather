package com.fantasygoalfather.observabilidade;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Propriedades de observabilidade e verificações periódicas (o agendamento é ligado em {@code config.AgendamentoConfig}). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({AlertasProperties.class, ObservabilidadeProperties.class})
class ObservabilidadeConfig {

    /**
     * Verificações periódicas de agenda dos jobs e da cota. Por padrão rodam a cada 5 min, começando 1 min após a
     * subida; ajuste com {@code app.observabilidade.intervalo-verificacoes} ({@code APP_OBSERVABILIDADE_INTERVALO})
     * e {@code app.observabilidade.atraso-inicial-verificacoes} ({@code APP_OBSERVABILIDADE_ATRASO_INICIAL}), no
     * formato {@code 5m} ou {@code PT5M}. O intervalo conta do fim de uma verificação ao início da próxima.
     * Desligue com {@code app.observabilidade.verificacoes-habilitadas=false} (perfil de testes).
     */
    @Component
    @ConditionalOnProperty(name = "app.observabilidade.verificacoes-habilitadas", havingValue = "true", matchIfMissing = true)
    static class VerificacoesAgendadas {

        private static final Logger log = LoggerFactory.getLogger(VerificacoesAgendadas.class);

        private final VerificadorAgenda agenda;
        private final VerificadorCota cota;

        /**
         * Recebe as propriedades só para que a validação delas (intervalo positivo) rode antes de o agendamento ler
         * os mesmos valores pelos placeholders abaixo, com uma mensagem clara.
         */
        VerificacoesAgendadas(VerificadorAgenda agenda, VerificadorCota cota, ObservabilidadeProperties props) {
            this.agenda = agenda;
            this.cota = cota;
        }

        @Scheduled(
                initialDelayString = "${app.observabilidade.atraso-inicial-verificacoes:1m}",
                fixedDelayString = "${app.observabilidade.intervalo-verificacoes:5m}")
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
