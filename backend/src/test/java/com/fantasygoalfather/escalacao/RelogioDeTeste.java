package com.fantasygoalfather.escalacao;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Relógio controlado pelo teste: começa num instante fixo e só anda quando o teste manda. */
public class RelogioDeTeste extends Clock {

    private volatile Instant agora;

    public RelogioDeTeste(Instant agora) {
        this.agora = agora;
    }

    public void ajustar(OffsetDateTime instante) {
        this.agora = instante.toInstant();
    }

    public OffsetDateTime agora() {
        return agora.atOffset(ZoneOffset.UTC);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return agora;
    }

    /** Troca o relógio do sistema ({@code RelogioConfig}) pelo controlado. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        @Primary
        RelogioDeTeste relogioDeTeste() {
            return new RelogioDeTeste(Instant.parse("2027-01-27T12:00:00Z"));
        }
    }
}
