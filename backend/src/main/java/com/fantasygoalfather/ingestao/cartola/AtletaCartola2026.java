package com.fantasygoalfather.ingestao.cartola;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.Posicao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/** Atleta do arquivo do Cartola 2026 (fim da temporada), com o vínculo opcional a um atleta do catálogo. */
@Entity
@Table(name = "atleta_cartola_2026")
public class AtletaCartola2026 implements Persistable<Long> {

    /** Como o vínculo com o atleta do catálogo foi feito. */
    public enum TipoVinculo {
        AUTOMATICO,
        MANUAL
    }

    @Id
    @Column(name = "cartola_id")
    private Long cartolaId;

    @Column(nullable = false, length = 100)
    private String apelido;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(name = "clube_cartola_id")
    private Long clubeCartolaId;

    @Column(name = "clube_abreviacao", length = 10)
    private String clubeAbreviacao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "posicao_id", nullable = false)
    private Posicao posicao;

    @Column(name = "status_cartola_id")
    private Integer statusCartolaId;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal preco;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal media;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal variacao;

    @Column(nullable = false)
    private Integer jogos;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Integer> scouts = new LinkedHashMap<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "atleta_id")
    private Atleta atleta;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TipoVinculo vinculo;

    @Transient
    private boolean novo = true;

    protected AtletaCartola2026() {
    }

    public AtletaCartola2026(Long cartolaId) {
        this.cartolaId = cartolaId;
    }

    /** Atualiza os dados vindos do arquivo, sem mexer no vínculo. */
    void atualizar(String apelido, String nome, Long clubeCartolaId, String clubeAbreviacao, Posicao posicao,
            Integer statusCartolaId, BigDecimal preco, BigDecimal media, BigDecimal variacao, Integer jogos,
            Map<String, Integer> scouts) {
        this.apelido = apelido;
        this.nome = nome;
        this.clubeCartolaId = clubeCartolaId;
        this.clubeAbreviacao = clubeAbreviacao;
        this.posicao = posicao;
        this.statusCartolaId = statusCartolaId;
        this.preco = preco;
        this.media = media;
        this.variacao = variacao;
        this.jogos = jogos;
        this.scouts = new LinkedHashMap<>(scouts);
    }

    void vincular(Atleta atleta, TipoVinculo vinculo) {
        this.atleta = atleta;
        this.vinculo = vinculo;
    }

    void desvincular() {
        this.atleta = null;
        this.vinculo = null;
    }

    public boolean isVinculado() {
        return atleta != null;
    }

    @Override
    public Long getId() {
        return cartolaId;
    }

    @Override
    public boolean isNew() {
        return novo;
    }

    @PostLoad
    @PostPersist
    void marcarExistente() {
        this.novo = false;
    }

    public Long getCartolaId() {
        return cartolaId;
    }

    public String getApelido() {
        return apelido;
    }

    public String getNome() {
        return nome;
    }

    public Long getClubeCartolaId() {
        return clubeCartolaId;
    }

    public String getClubeAbreviacao() {
        return clubeAbreviacao;
    }

    public Posicao getPosicao() {
        return posicao;
    }

    public Integer getStatusCartolaId() {
        return statusCartolaId;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public BigDecimal getMedia() {
        return media;
    }

    public BigDecimal getVariacao() {
        return variacao;
    }

    public Integer getJogos() {
        return jogos;
    }

    public Map<String, Integer> getScouts() {
        return scouts;
    }

    public Atleta getAtleta() {
        return atleta;
    }

    public TipoVinculo getVinculo() {
        return vinculo;
    }
}
