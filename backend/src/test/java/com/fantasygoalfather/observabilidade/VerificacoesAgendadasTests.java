package com.fantasygoalfather.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Intervalo e atraso inicial das verificações periódicas ({@code app.observabilidade.*}), sem banco. */
class VerificacoesAgendadasTests {

    private final VerificadorAgenda agenda = mock(VerificadorAgenda.class);
    private final VerificadorCota cota = mock(VerificadorCota.class);

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(ObservabilidadeConfig.class, Agendamento.class)
            .withBean(VerificadorAgenda.class, () -> agenda)
            .withBean(VerificadorCota.class, () -> cota);

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Agendamento {
    }

    @Test
    void semConfiguracaoVerificaACada5MinComecando1MinAposASubida() {
        contexto.run(ctx -> {
            ObservabilidadeProperties props = ctx.getBean(ObservabilidadeProperties.class);
            assertThat(props.intervaloVerificacoes()).isEqualTo(Duration.ofMinutes(5));
            assertThat(props.atrasoInicialVerificacoes()).isEqualTo(Duration.ofMinutes(1));
            assertThat(ctx).hasSingleBean(ObservabilidadeConfig.VerificacoesAgendadas.class);
        });
    }

    @Test
    void aceitaIntervaloCustomizadoNosDoisFormatos() {
        contexto.withPropertyValues(
                        "app.observabilidade.intervalo-verificacoes=15m",
                        "app.observabilidade.atraso-inicial-verificacoes=PT30S")
                .run(ctx -> {
                    ObservabilidadeProperties props = ctx.getBean(ObservabilidadeProperties.class);
                    assertThat(props.intervaloVerificacoes()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(props.atrasoInicialVerificacoes()).isEqualTo(Duration.ofSeconds(30));
                });
    }

    @Test
    void intervaloZeroImpedeASubida() {
        contexto.withPropertyValues("app.observabilidade.intervalo-verificacoes=0s")
                .run(ctx -> assertThat(ctx).getFailure().rootCause()
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("APP_OBSERVABILIDADE_INTERVALO")
                        .hasMessageContaining("precisa ser positivo"));
    }

    @Test
    void intervaloNegativoImpedeASubida() {
        contexto.withPropertyValues("app.observabilidade.intervalo-verificacoes=-5m")
                .run(ctx -> assertThat(ctx).getFailure().rootCause()
                        .hasMessageContaining("precisa ser positivo"));
    }

    @Test
    void atrasoInicialNegativoImpedeASubidaMasZeroPode() {
        contexto.withPropertyValues("app.observabilidade.atraso-inicial-verificacoes=-1s")
                .run(ctx -> assertThat(ctx).getFailure().rootCause()
                        .hasMessageContaining("APP_OBSERVABILIDADE_ATRASO_INICIAL")
                        .hasMessageContaining("não pode ser negativo"));
        contexto.withPropertyValues(
                        "app.observabilidade.verificacoes-habilitadas=false",
                        "app.observabilidade.atraso-inicial-verificacoes=0s")
                .run(ctx -> assertThat(ctx).hasNotFailed()
                        .getBean(ObservabilidadeProperties.class)
                        .extracting(ObservabilidadeProperties::atrasoInicialVerificacoes,
                                InstanceOfAssertFactories.DURATION)
                        .isZero());
    }

    @Test
    void comIntervaloCurtoVerificaMaisDeUmaVez() {
        contexto.withPropertyValues(
                        "app.observabilidade.intervalo-verificacoes=100ms",
                        "app.observabilidade.atraso-inicial-verificacoes=0s")
                .run(ctx -> {
                    verify(agenda, timeout(5_000).atLeast(2)).verificar();
                    verify(cota, timeout(5_000).atLeast(2)).verificar();
                });
    }

    @Test
    void desligadasNaoAgendamNada() {
        contexto.withPropertyValues(
                        "app.observabilidade.verificacoes-habilitadas=false",
                        "app.observabilidade.intervalo-verificacoes=100ms",
                        "app.observabilidade.atraso-inicial-verificacoes=0s")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(ObservabilidadeConfig.VerificacoesAgendadas.class));
    }
}
