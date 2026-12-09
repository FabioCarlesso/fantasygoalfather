package com.fantasygoalfather.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Liga uma entidade interna ao ID dela num provedor externo (API-Football, Cartola). */
@Entity
@Table(name = "mapeamento_externo")
public class MapeamentoExterno {

    /** Entidades que podem ser mapeadas. */
    public enum Entidade {
        TEMPORADA,
        RODADA,
        CLUBE,
        ATLETA,
        PARTIDA
    }

    /** Provedores de dados conhecidos. */
    public enum Provedor {
        API_FOOTBALL,
        CARTOLA
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Entidade entidade;

    @Column(name = "id_interno", nullable = false)
    private Long idInterno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Provedor provedor;

    @Column(name = "id_externo", nullable = false, length = 50)
    private String idExterno;

    protected MapeamentoExterno() {
    }

    public MapeamentoExterno(Entidade entidade, Long idInterno, Provedor provedor, String idExterno) {
        this.entidade = entidade;
        this.idInterno = idInterno;
        this.provedor = provedor;
        this.idExterno = idExterno;
    }

    public Long getId() {
        return id;
    }

    public Entidade getEntidade() {
        return entidade;
    }

    public Long getIdInterno() {
        return idInterno;
    }

    public Provedor getProvedor() {
        return provedor;
    }

    public String getIdExterno() {
        return idExterno;
    }
}
