package com.fantasygoalfather.escalacao;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** Atleta escalado e o preço pago por ele. */
@Embeddable
public class EscalacaoAtleta {

    @Column(name = "atleta_id", nullable = false)
    private Long atletaId;

    @Column(name = "preco_compra", nullable = false, precision = 6, scale = 2)
    private BigDecimal precoCompra;

    protected EscalacaoAtleta() {
    }

    public EscalacaoAtleta(Long atletaId, BigDecimal precoCompra) {
        this.atletaId = atletaId;
        this.precoCompra = precoCompra;
    }

    public Long getAtletaId() {
        return atletaId;
    }

    public BigDecimal getPrecoCompra() {
        return precoCompra;
    }
}
