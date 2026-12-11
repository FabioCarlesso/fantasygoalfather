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

/** Partida de uma rodada. O placar fica nulo até o jogo começar. */
@Entity
@Table(name = "partida")
public class Partida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rodada_id", nullable = false)
    private Rodada rodada;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clube_casa_id", nullable = false)
    private Clube clubeCasa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clube_visitante_id", nullable = false)
    private Clube clubeVisitante;

    @Column(name = "placar_casa")
    private Integer placarCasa;

    @Column(name = "placar_visitante")
    private Integer placarVisitante;

    @Column(name = "data_hora")
    private OffsetDateTime dataHora;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusPartida status;

    /** Status, placar, data e rodada definidos pelo ADMIN: a sincronização não altera a partida. */
    @Column(name = "resultado_manual", nullable = false)
    private boolean resultadoManual;

    protected Partida() {
    }

    public Partida(Rodada rodada, Clube clubeCasa, Clube clubeVisitante, OffsetDateTime dataHora,
            StatusPartida status) {
        this.rodada = rodada;
        this.clubeCasa = clubeCasa;
        this.clubeVisitante = clubeVisitante;
        this.dataHora = dataHora;
        this.status = status;
    }

    /** Atualiza rodada, data, status e placar (ex.: jogo remarcado ou encerrado, vindo do provedor). */
    public void atualizar(Rodada rodada, OffsetDateTime dataHora, StatusPartida status, Integer placarCasa,
            Integer placarVisitante) {
        this.rodada = rodada;
        this.dataHora = dataHora;
        this.status = status;
        this.placarCasa = placarCasa;
        this.placarVisitante = placarVisitante;
    }

    public boolean isResultadoManual() {
        return resultadoManual;
    }

    public Long getId() {
        return id;
    }

    public Rodada getRodada() {
        return rodada;
    }

    public Clube getClubeCasa() {
        return clubeCasa;
    }

    public Clube getClubeVisitante() {
        return clubeVisitante;
    }

    public Integer getPlacarCasa() {
        return placarCasa;
    }

    public Integer getPlacarVisitante() {
        return placarVisitante;
    }

    public OffsetDateTime getDataHora() {
        return dataHora;
    }

    public StatusPartida getStatus() {
        return status;
    }
}
