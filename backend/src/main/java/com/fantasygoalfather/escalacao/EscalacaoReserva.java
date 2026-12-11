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

    /** Reserva de luxo (#33): no máximo um por escalação. */
    @Column(nullable = false)
    private boolean luxo;

    protected EscalacaoReserva() {
    }

    public EscalacaoReserva(Long atletaId) {
        this(atletaId, false);
    }

    public EscalacaoReserva(Long atletaId, boolean luxo) {
        this.atletaId = atletaId;
        this.luxo = luxo;
    }

    public boolean isLuxo() {
        return luxo;
    }

    public Long getAtletaId() {
        return atletaId;
    }

    public Long getSubstituiuId() {
        return substituiuId;
    }
}
