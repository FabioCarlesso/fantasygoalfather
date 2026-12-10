package com.fantasygoalfather.observabilidade;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Verificações periódicas ({@code app.observabilidade.*}).
 *
 * @param verificacoesHabilitadas   liga o agendamento das verificações de agenda e de cota (desligado nos testes)
 * @param intervaloVerificacoes     espera entre o fim de uma verificação e o início da próxima
 *                                  ({@code APP_OBSERVABILIDADE_INTERVALO}, padrão {@code 5m}); precisa ser positivo.
 *                                  O alerta de cota pode chegar até um intervalo depois de a cota passar do limite
 * @param atrasoInicialVerificacoes espera entre a subida do app e a primeira verificação
 *                                  ({@code APP_OBSERVABILIDADE_ATRASO_INICIAL}, padrão {@code 1m}); zero ou positivo
 * @param cotaAlertaPercentual      percentual da cota diária que dispara o alerta (uma vez por dia)
 * @param jobs                      intervalo máximo entre duas execuções de cada job; passado esse tempo sem
 *                                  rodar, sai um alerta. Ex.: {@code sync-api-football: 26h}
 */
@ConfigurationProperties("app.observabilidade")
public record ObservabilidadeProperties(
        @DefaultValue("true") boolean verificacoesHabilitadas,
        @DefaultValue("5m") Duration intervaloVerificacoes,
        @DefaultValue("1m") Duration atrasoInicialVerificacoes,
        @DefaultValue("80") int cotaAlertaPercentual,
        Map<String, Duration> jobs) {

    public ObservabilidadeProperties {
        if (intervaloVerificacoes == null || intervaloVerificacoes.isZero() || intervaloVerificacoes.isNegative()) {
            throw new IllegalArgumentException("app.observabilidade.intervalo-verificacoes"
                    + " (APP_OBSERVABILIDADE_INTERVALO) precisa ser positivo, ex.: 5m; recebido: "
                    + intervaloVerificacoes);
        }
        if (atrasoInicialVerificacoes == null || atrasoInicialVerificacoes.isNegative()) {
            throw new IllegalArgumentException("app.observabilidade.atraso-inicial-verificacoes"
                    + " (APP_OBSERVABILIDADE_ATRASO_INICIAL) não pode ser negativo, ex.: 1m; recebido: "
                    + atrasoInicialVerificacoes);
        }
        jobs = jobs == null ? Map.of() : Map.copyOf(jobs);
    }
}
