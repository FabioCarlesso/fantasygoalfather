package com.fantasygoalfather.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Rodada de uma temporada, com o estado do ciclo e o horário de fechamento do mercado. */
@Entity
@Table(name = "rodada")
public class Rodada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "temporada_id", nullable = false)
    private Temporada temporada;

    @Column(nullable = false)
    private Integer numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusRodada status;

    @Column(name = "fechamento_mercado")
    private OffsetDateTime fechamentoMercado;

    protected Rodada() {
    }

    public Rodada(Temporada temporada, Integer numero, StatusRodada status, OffsetDateTime fechamentoMercado) {
        this.temporada = temporada;
        this.numero = numero;
        this.status = status;
        this.fechamentoMercado = fechamentoMercado;
    }

    public Long getId() {
        return id;
    }

    public Temporada getTemporada() {
        return temporada;
    }

    public Integer getNumero() {
        return numero;
    }

    public StatusRodada getStatus() {
        return status;
    }

    public OffsetDateTime getFechamentoMercado() {
        return fechamentoMercado;
    }
}
