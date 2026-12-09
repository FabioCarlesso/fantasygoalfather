package com.fantasygoalfather.regras;

import com.fantasygoalfather.catalogo.Temporada;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;

/** Peso de um scout (G, A, SG...) numa temporada e as posições em que ele pontua. */
@Entity
@Table(name = "regra_scout")
public class RegraScout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "temporada_id", nullable = false)
    private Temporada temporada;

    @Column(nullable = false, length = 5)
    private String codigo;

    @Column(nullable = false, length = 100)
    private String descricao;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal peso;

    @Convert(converter = ListaPosicoesConverter.class)
    @Column(name = "posicoes_aplicaveis", nullable = false, length = 50)
    private List<String> posicoesAplicaveis;

    @Column(nullable = false)
    private Integer ordem;

    protected RegraScout() {
    }

    public void atualizar(String descricao, BigDecimal peso, List<String> posicoesAplicaveis) {
        this.descricao = descricao;
        this.peso = peso;
        this.posicoesAplicaveis = List.copyOf(posicoesAplicaveis);
    }

    public Long getId() {
        return id;
    }

    public Temporada getTemporada() {
        return temporada;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public BigDecimal getPeso() {
        return peso;
    }

    public List<String> getPosicoesAplicaveis() {
        return posicoesAplicaveis;
    }

    public Integer getOrdem() {
        return ordem;
    }
}
