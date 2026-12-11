package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.Esquema;
import com.fantasygoalfather.catalogo.Rodada;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Escalação de um time numa rodada: esquema, capitão e atletas com o preço de compra. */
@Entity
@Table(name = "escalacao")
public class Escalacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "time_id", nullable = false)
    private Time time;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rodada_id", nullable = false)
    private Rodada rodada;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "esquema_id", nullable = false)
    private Esquema esquema;

    @Column(name = "capitao_id")
    private Long capitaoId;

    /** Cópia automática da última escalação, feita na abertura do mercado para quem não escalou. */
    @Column(nullable = false)
    private boolean copiada;

    @Column(name = "atualizada_em", nullable = false)
    private OffsetDateTime atualizadaEm;

    @ElementCollection
    @CollectionTable(name = "escalacao_atleta", joinColumns = @JoinColumn(name = "escalacao_id"))
    private List<EscalacaoAtleta> atletas = new ArrayList<>();

    /** Reservas por posição (#55): fora do custo e do patrimônio. */
    @ElementCollection
    @CollectionTable(name = "escalacao_reserva", joinColumns = @JoinColumn(name = "escalacao_id"))
    private List<EscalacaoReserva> reservas = new ArrayList<>();

    protected Escalacao() {
    }

    public Escalacao(Time time, Rodada rodada) {
        this.time = time;
        this.rodada = rodada;
    }

    /** Troca esquema, capitão e atletas, sem reservas. */
    public void definir(Esquema esquema, Long capitaoId, List<EscalacaoAtleta> atletas, boolean copiada,
            OffsetDateTime quando) {
        definir(esquema, capitaoId, atletas, List.of(), copiada, quando);
    }

    /** Troca esquema, capitão, atletas e reservas, sem reserva de luxo. */
    public void definir(Esquema esquema, Long capitaoId, List<EscalacaoAtleta> atletas, List<Long> reservas,
            boolean copiada, OffsetDateTime quando) {
        definir(esquema, capitaoId, atletas, reservas, null, copiada, quando);
    }

    /** Troca esquema, capitão, atletas, reservas e o reserva de luxo (um dos reservas, ou nulo). */
    public void definir(Esquema esquema, Long capitaoId, List<EscalacaoAtleta> atletas, List<Long> reservas,
            Long reservaLuxo, boolean copiada, OffsetDateTime quando) {
        this.reservas.clear();
        reservas.forEach(id -> this.reservas.add(new EscalacaoReserva(id, id.equals(reservaLuxo))));
        this.esquema = esquema;
        this.capitaoId = capitaoId;
        this.atletas.clear();
        this.atletas.addAll(atletas);
        this.copiada = copiada;
        this.atualizadaEm = quando;
    }

    public Long getId() {
        return id;
    }

    public Time getTime() {
        return time;
    }

    public Rodada getRodada() {
        return rodada;
    }

    public Esquema getEsquema() {
        return esquema;
    }

    public Long getCapitaoId() {
        return capitaoId;
    }

    public boolean isCopiada() {
        return copiada;
    }

    public OffsetDateTime getAtualizadaEm() {
        return atualizadaEm;
    }

    public List<EscalacaoAtleta> getAtletas() {
        return atletas;
    }

    public List<EscalacaoReserva> getReservas() {
        return reservas;
    }

    /** O reserva de luxo, ou nulo. */
    public Long getReservaLuxoId() {
        return reservas.stream().filter(EscalacaoReserva::isLuxo).map(EscalacaoReserva::getAtletaId).findFirst()
                .orElse(null);
    }
}
