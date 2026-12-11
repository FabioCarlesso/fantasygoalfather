package com.fantasygoalfather.regras;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Parâmetros do jogo de uma temporada (docs/REGRAS.md). Uma linha por temporada. */
@Entity
@Table(name = "config_jogo")
public class ConfigJogo {

    @Id
    @Column(name = "temporada_id")
    private Long temporadaId;

    @Column(name = "multiplicador_capitao", nullable = false, precision = 4, scale = 2)
    private BigDecimal multiplicadorCapitao;

    @Column(name = "cartoletas_iniciais", nullable = false, precision = 8, scale = 2)
    private BigDecimal cartoletasIniciais;

    @Column(name = "minutos_minimos_sg", nullable = false)
    private Integer minutosMinimosSg;

    @Column(name = "minutos_fechamento_mercado", nullable = false)
    private Integer minutosFechamentoMercado;

    @Enumerated(EnumType.STRING)
    @Column(name = "partida_fora_janela", nullable = false, length = 20)
    private PartidaForaDaJanela partidaForaDaJanela;

    @Column(name = "bloquear_indisponivel", nullable = false)
    private boolean bloquearIndisponivel;

    /** Amarelos acumulados que suspendem o atleta para a rodada seguinte (CV sempre suspende). */
    @Column(name = "amarelos_para_suspensao", nullable = false)
    private Integer amarelosParaSuspensao = 3;

    @Embedded
    private ParametrosValorizacao valorizacao;

    /** Reservas por posição ligadas na temporada (#55). */
    @Column(nullable = false)
    private boolean reservas = true;

    @Column(name = "reserva_luxo", nullable = false)
    private boolean reservaLuxo = true;

    protected ConfigJogo() {
    }

    public void atualizar(BigDecimal multiplicadorCapitao, BigDecimal cartoletasIniciais, Integer minutosMinimosSg,
            Integer minutosFechamentoMercado, PartidaForaDaJanela partidaForaDaJanela,
            boolean bloquearIndisponivel) {
        this.multiplicadorCapitao = multiplicadorCapitao;
        this.cartoletasIniciais = cartoletasIniciais;
        this.minutosMinimosSg = minutosMinimosSg;
        this.minutosFechamentoMercado = minutosFechamentoMercado;
        this.partidaForaDaJanela = partidaForaDaJanela;
        this.bloquearIndisponivel = bloquearIndisponivel;
    }

    public void definirAmarelosParaSuspensao(Integer amarelosParaSuspensao) {
        this.amarelosParaSuspensao = amarelosParaSuspensao;
    }

    public void definirReservas(boolean reservas) {
        this.reservas = reservas;
    }

    public void definirReservaLuxo(boolean reservaLuxo) {
        this.reservaLuxo = reservaLuxo;
    }

    public void definirValorizacao(ParametrosValorizacao valorizacao) {
        this.valorizacao = valorizacao;
    }

    public Long getTemporadaId() {
        return temporadaId;
    }

    public BigDecimal getMultiplicadorCapitao() {
        return multiplicadorCapitao;
    }

    public BigDecimal getCartoletasIniciais() {
        return cartoletasIniciais;
    }

    public Integer getMinutosMinimosSg() {
        return minutosMinimosSg;
    }

    public Integer getMinutosFechamentoMercado() {
        return minutosFechamentoMercado;
    }

    public PartidaForaDaJanela getPartidaForaDaJanela() {
        return partidaForaDaJanela;
    }

    public boolean isBloquearIndisponivel() {
        return bloquearIndisponivel;
    }

    public Integer getAmarelosParaSuspensao() {
        return amarelosParaSuspensao;
    }

    public boolean isReservas() {
        return reservas;
    }

    /** Reserva de luxo (#33): só vale com as reservas ligadas. */
    public boolean isReservaLuxo() {
        return reservaLuxo;
    }

    public ParametrosValorizacao getValorizacao() {
        return valorizacao;
    }
}
