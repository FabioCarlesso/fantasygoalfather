package com.fantasygoalfather.observabilidade;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Verificações periódicas ({@code app.observabilidade.*}).
 *
 * @param verificacoesHabilitadas liga o agendamento das verificações de agenda e de cota (desligado nos testes)
 * @param cotaAlertaPercentual    percentual da cota diária que dispara o alerta (uma vez por dia)
 * @param jobs                    intervalo máximo entre duas execuções de cada job; passado esse tempo sem
 *                                rodar, sai um alerta. Ex.: {@code sync-api-football: 26h}
 */
@ConfigurationProperties("app.observabilidade")
public record ObservabilidadeProperties(
        @DefaultValue("true") boolean verificacoesHabilitadas,
        @DefaultValue("80") int cotaAlertaPercentual,
        Map<String, Duration> jobs) {

    public ObservabilidadeProperties {
        jobs = jobs == null ? Map.of() : Map.copyOf(jobs);
    }
}
