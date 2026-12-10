package com.fantasygoalfather.conta;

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

/** Link de uso único para o usuário definir a senha. Só o SHA-256 do token é gravado. */
@Entity
@Table(name = "token_acesso")
public class TokenAcesso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(nullable = false, length = 64)
    private String hash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Tipo tipo;

    @Column(name = "expira_em", nullable = false)
    private OffsetDateTime expiraEm;

    @Column(name = "usado_em")
    private OffsetDateTime usadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criado_por")
    private Usuario criadoPor;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    protected TokenAcesso() {
        // JPA
    }

    public TokenAcesso(Usuario usuario, String hash, Tipo tipo, OffsetDateTime expiraEm, Usuario criadoPor) {
        this.usuario = usuario;
        this.hash = hash;
        this.tipo = tipo;
        this.expiraEm = expiraEm;
        this.criadoPor = criadoPor;
        this.criadoEm = OffsetDateTime.now();
    }

    public boolean validoEm(OffsetDateTime instante) {
        return usadoEm == null && expiraEm.isAfter(instante);
    }

    public void usar() {
        this.usadoEm = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public OffsetDateTime getExpiraEm() {
        return expiraEm;
    }

    public OffsetDateTime getUsadoEm() {
        return usadoEm;
    }

    /** Ativação (primeira senha) ou redefinição (já tinha senha). */
    public enum Tipo {
        ATIVACAO,
        REDEFINICAO
    }
}
