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

/** Atleta ou técnico. Preço e valorização ficam no módulo de mercado. */
@Entity
@Table(name = "atleta")
public class Atleta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(nullable = false, length = 100)
    private String apelido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "posicao_id", nullable = false)
    private Posicao posicao;

    /** Nulo quando o atleta está sem clube na Série A. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "clube_id")
    private Clube clube;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusAtleta status;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_origem", nullable = false, length = 20)
    private OrigemStatus statusOrigem = OrigemStatus.AUTOMATICO;

    @Column(name = "foto_url", length = 500)
    private String fotoUrl;

    protected Atleta() {
    }

    public Atleta(String nome, String apelido, Posicao posicao, Clube clube, StatusAtleta status) {
        this.nome = nome;
        this.apelido = apelido;
        this.posicao = posicao;
        this.clube = clube;
        this.status = status;
    }

    /** Muda o atleta de clube (nulo: sem clube na Série A). O id e o histórico continuam os mesmos. */
    public void transferirPara(Clube clube) {
        this.clube = clube;
    }

    public void definirFoto(String fotoUrl) {
        this.fotoUrl = fotoUrl;
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getApelido() {
        return apelido;
    }

    public Posicao getPosicao() {
        return posicao;
    }

    public Clube getClube() {
        return clube;
    }

    public StatusAtleta getStatus() {
        return status;
    }

    public OrigemStatus getStatusOrigem() {
        return statusOrigem;
    }

    /** Status definido pelo ADMIN: prevalece sobre o automático. */
    public void definirStatusManual(StatusAtleta status) {
        this.status = status;
        this.statusOrigem = OrigemStatus.MANUAL;
    }

    /** Devolve o atleta ao status automático, a partir do padrão "provável". */
    public void voltarAoStatusAutomatico() {
        this.status = StatusAtleta.PROVAVEL;
        this.statusOrigem = OrigemStatus.AUTOMATICO;
    }

    public String getFotoUrl() {
        return fotoUrl;
    }

    /** Corrige a posição (ex.: LAT ou ZAG a partir do arquivo do Cartola, onde a API só diz "Defender"). */
    public void definirPosicao(Posicao posicao) {
        this.posicao = posicao;
    }
}
