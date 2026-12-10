package com.fantasygoalfather.escalacao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Time de um participante: um por usuário, de uma temporada para a outra. */
@Entity
@Table(name = "time")
public class Time {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, unique = true)
    private Long usuarioId;

    @Column(nullable = false, length = 40)
    private String nome;

    @Column(length = 500)
    private String escudo;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    protected Time() {
    }

    public Time(Long usuarioId, String nome, String escudo, OffsetDateTime criadoEm) {
        this.usuarioId = usuarioId;
        this.nome = nome;
        this.escudo = escudo;
        this.criadoEm = criadoEm;
    }

    public void editar(String nome, String escudo) {
        this.nome = nome;
        this.escudo = escudo;
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public String getNome() {
        return nome;
    }

    public String getEscudo() {
        return escudo;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }
}
