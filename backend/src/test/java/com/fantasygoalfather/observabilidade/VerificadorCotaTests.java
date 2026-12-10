package com.fantasygoalfather.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fantasygoalfather.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Alerta de cota da API-Football: sai uma vez por dia ao atingir 80%. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, VerificadorCotaTests.Cota.class})
@ActiveProfiles("test")
class VerificadorCotaTests {

    @MockitoBean
    private Alertas alertas;

    @Autowired
    private VerificadorCota verificador;

    @Autowired
    private CotaFalsa cota;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void limpar() {
        jdbc.sql("DELETE FROM alerta_enviado").update();
        clearInvocations(alertas);
    }

    @Test
    void abaixoDe80PorCentoNaoAlerta() {
        cota.consumo = 79;

        assertThat(verificador.verificar()).isFalse();
        verify(alertas, never()).enviar(anyString());
        assertThat(verificador.situacao()).hasValueSatisfying(s -> assertThat(s.percentual()).isEqualTo(79));
    }

    @Test
    void aos80PorCentoAlertaUmaVezPorDia() {
        Instant hoje = Instant.parse("2027-01-27T15:00:00Z");
        cota.consumo = 80;

        assertThat(verificador.verificar(hoje)).isTrue();
        verify(alertas).enviar(contains("Cota da API-Football em 80%: 80 de 100"));

        cota.consumo = 95;
        assertThat(verificador.verificar(hoje.plus(Duration.ofHours(2)))).isFalse();
        verify(alertas, times(1)).enviar(anyString());

        // No dia seguinte (UTC), alerta de novo.
        assertThat(verificador.verificar(hoje.plus(Duration.ofDays(1)))).isTrue();
        verify(alertas, times(2)).enviar(anyString());
    }

    @Test
    void limiteZeroDesligaOAlerta() {
        cota.consumo = 500;
        cota.limite = 0;
        try {
            assertThat(verificador.verificar()).isFalse();
            verify(alertas, never()).enviar(anyString());
        } finally {
            cota.limite = 100;
        }
    }

    static class CotaFalsa implements ConsumoCota {

        int consumo;
        int limite = 100;

        @Override
        public int consumoHoje() {
            return consumo;
        }

        @Override
        public int limiteDiario() {
            return limite;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Cota {

        // Primária: no app real a guarda de cota da ingestão (QuotaGuard) também implementa ConsumoCota.
        @Bean
        @Primary
        CotaFalsa cotaFalsa() {
            return new CotaFalsa();
        }
    }
}
