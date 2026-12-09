package com.fantasygoalfather.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Temporada do Brasileirão (ex.: 2027). Só uma fica marcada como atual. */
@Entity
@Table(name = "temporada")
public class Temporada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Integer ano;

    @Column(nullable = false)
    private boolean atual;

    protected Temporada() {
    }

    public Temporada(Integer ano, boolean atual) {
        this.ano = ano;
        this.atual = atual;
    }

    public Long getId() {
        return id;
    }

    public Integer getAno() {
        return ano;
    }

    public boolean isAtual() {
        return atual;
    }
}
