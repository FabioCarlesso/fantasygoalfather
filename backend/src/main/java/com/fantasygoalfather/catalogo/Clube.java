package com.fantasygoalfather.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Clube da Série A. */
@Entity
@Table(name = "clube")
public class Clube {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(nullable = false, length = 5)
    private String abreviacao;

    @Column(name = "escudo_url", length = 500)
    private String escudoUrl;

    protected Clube() {
    }

    public Clube(String nome, String abreviacao, String escudoUrl) {
        this.nome = nome;
        this.abreviacao = abreviacao;
        this.escudoUrl = escudoUrl;
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getAbreviacao() {
        return abreviacao;
    }

    public String getEscudoUrl() {
        return escudoUrl;
    }
}
