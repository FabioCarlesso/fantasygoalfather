package com.fantasygoalfather.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Posição do atleta (GOL, LAT, ZAG, MEI, ATA, TEC). Seed na migration V2, com os IDs do Cartola. */
@Entity
@Table(name = "posicao")
public class Posicao {

    @Id
    private Integer id;

    @Column(nullable = false, unique = true, length = 3)
    private String codigo;

    @Column(nullable = false, length = 30)
    private String nome;

    protected Posicao() {
    }

    public Integer getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }
}
