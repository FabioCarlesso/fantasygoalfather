package com.fantasygoalfather.conta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Participante da liga, criado no primeiro login com Google. */
@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 1000)
    private String foto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Papel papel;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "ultimo_acesso", nullable = false)
    private OffsetDateTime ultimoAcesso;

    protected Usuario() {
        // JPA
    }

    public Usuario(String email, String nome, String foto, Papel papel) {
        OffsetDateTime agora = OffsetDateTime.now();
        this.email = email;
        this.nome = nome;
        this.foto = foto;
        this.papel = papel;
        this.criadoEm = agora;
        this.ultimoAcesso = agora;
    }

    /** Atualiza nome e foto com o que o Google devolveu e marca o acesso. */
    public void registrarAcesso(String nome, String foto) {
        this.nome = nome;
        this.foto = foto;
        this.ultimoAcesso = OffsetDateTime.now();
    }

    public void promoverAAdmin() {
        this.papel = Papel.ADMIN;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getNome() {
        return nome;
    }

    public String getFoto() {
        return foto;
    }

    public Papel getPapel() {
        return papel;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public OffsetDateTime getUltimoAcesso() {
        return ultimoAcesso;
    }
}
