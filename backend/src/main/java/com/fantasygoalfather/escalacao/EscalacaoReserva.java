package com.fantasygoalfather.escalacao;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Reserva da escalação e, depois da consolidação, o titular que ele substituiu. */
@Embeddable
public class EscalacaoReserva {

    @Column(name = "atleta_id", nullable = false)
    private Long atletaId;

    @Column(name = "substituiu_id")
    private Long substituiuId;

    protected EscalacaoReserva() {
    }

    public EscalacaoReserva(Long atletaId) {
        this.atletaId = atletaId;
    }

    public Long getAtletaId() {
        return atletaId;
    }

    public Long getSubstituiuId() {
        return substituiuId;
    }
}
