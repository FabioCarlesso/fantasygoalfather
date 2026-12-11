package com.fantasygoalfather.liga;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Liga: segue de uma temporada para a outra (o ranking é por temporada). Os membros ficam em {@code liga_membro}. */
@Entity
@Table(name = "liga")
public class Liga {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoLiga tipo;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private ConfigLiga config;

    @Column(name = "convite_hash", unique = true, length = 64)
    private String conviteHash;

    @Column(name = "convite_criado_em")
    private OffsetDateTime conviteCriadoEm;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    protected Liga() {
        // JPA
    }

    public Liga(String nome, TipoLiga tipo, ConfigLiga config, Long criadoPor, OffsetDateTime criadoEm) {
        this.nome = nome;
        this.tipo = tipo;
        this.config = config;
        this.criadoPor = criadoPor;
        this.criadoEm = criadoEm;
    }

    public void editar(String nome, ConfigLiga config) {
        this.nome = nome;
        this.config = config;
    }

    /** Troca o link de convite: o anterior deixa de valer. */
    public void gerarConvite(String hash, OffsetDateTime quando) {
        this.conviteHash = hash;
        this.conviteCriadoEm = quando;
    }

    public void revogarConvite() {
        this.conviteHash = null;
        this.conviteCriadoEm = null;
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public TipoLiga getTipo() {
        return tipo;
    }

    public ConfigLiga getConfig() {
        return config;
    }

    public OffsetDateTime getConviteCriadoEm() {
        return conviteCriadoEm;
    }
}
