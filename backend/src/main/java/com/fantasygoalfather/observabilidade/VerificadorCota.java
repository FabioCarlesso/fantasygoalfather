package com.fantasygoalfather.observabilidade;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Confere o consumo da cota diária da API-Football e alerta, uma vez por dia, ao atingir
 * {@code app.observabilidade.cota-alerta-percentual} (80%). Sem {@link ConsumoCota} no contexto, não faz nada.
 */
@Component
class VerificadorCota {

    private static final Logger log = LoggerFactory.getLogger(VerificadorCota.class);

    private final ObjectProvider<ConsumoCota> consumo;
    private final AlertasUnicos alertas;
    private final int percentualAlerta;

    VerificadorCota(ObjectProvider<ConsumoCota> consumo, AlertasUnicos alertas, ObservabilidadeProperties props) {
        this.consumo = consumo;
        this.alertas = alertas;
        this.percentualAlerta = props.cotaAlertaPercentual();
    }

    /** Consumo de hoje, ou vazio se não há guarda de cota. */
    Optional<SituacaoCota> situacao() {
        ConsumoCota cota = consumo.getIfAvailable();
        if (cota == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new SituacaoCota(cota.consumoHoje(), cota.limiteDiario(), percentualAlerta));
        } catch (RuntimeException e) {
            log.warn("Não foi possível ler o consumo da cota: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** Alerta se o consumo passou do limite de alerta. Devolve se enviou o alerta agora. */
    boolean verificar() {
        return verificar(Instant.now());
    }

    boolean verificar(Instant agora) {
        Optional<SituacaoCota> situacao = situacao();
        if (situacao.isEmpty() || !situacao.get().atingiuAlerta()) {
            return false;
        }
        SituacaoCota s = situacao.get();
        // O dia da cota da API-Football vira à meia-noite UTC.
        LocalDate dia = LocalDate.ofInstant(agora, ZoneOffset.UTC);
        return alertas.enviarUmaVez("cota:" + dia, "Cota da API-Football em " + s.percentual() + "%: "
                + s.consumoHoje() + " de " + s.limiteDiario() + " requisições hoje (" + dia + ", UTC)");
    }

    /** Consumo da cota no dia. */
    record SituacaoCota(int consumoHoje, int limiteDiario, int percentualAlerta) {

        int percentual() {
            return limiteDiario <= 0 ? 0 : (int) Math.floor(consumoHoje * 100.0 / limiteDiario);
        }

        boolean atingiuAlerta() {
            return limiteDiario > 0 && consumoHoje * 100L >= (long) percentualAlerta * limiteDiario;
        }
    }
}
