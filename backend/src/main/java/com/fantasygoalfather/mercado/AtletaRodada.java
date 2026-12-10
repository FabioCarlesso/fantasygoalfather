package com.fantasygoalfather.mercado;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.Rodada;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Preço, variação, média e jogos de um atleta no mercado da rodada, e os pontos que ele fez nela.
 * A média e os jogos são os acumulados até a rodada anterior; {@code pontos} fica nulo até a consolidação.
 */
@Entity
@Table(name = "atleta_rodada")
public class AtletaRodada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "atleta_id", nullable = false)
    private Atleta atleta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rodada_id", nullable = false)
    private Rodada rodada;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal preco;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal variacao;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal media;

    @Column(precision = 6, scale = 2)
    private BigDecimal pontos;

    @Column(nullable = false)
    private Integer jogos;

    protected AtletaRodada() {
    }

    public AtletaRodada(Atleta atleta, Rodada rodada, BigDecimal preco, BigDecimal variacao, BigDecimal media,
            Integer jogos) {
        this.atleta = atleta;
        this.rodada = rodada;
        this.preco = preco;
        this.variacao = variacao;
        this.media = media;
        this.jogos = jogos;
    }

    /** Pontos do atleta na rodada (consolidação). */
    public void registrarPontos(BigDecimal pontos) {
        this.pontos = pontos;
    }

    public Long getId() {
        return id;
    }

    public Atleta getAtleta() {
        return atleta;
    }

    public Rodada getRodada() {
        return rodada;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public BigDecimal getVariacao() {
        return variacao;
    }

    public BigDecimal getMedia() {
        return media;
    }

    public BigDecimal getPontos() {
        return pontos;
    }

    public Integer getJogos() {
        return jogos;
    }
}
