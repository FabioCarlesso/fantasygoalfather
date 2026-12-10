package com.fantasygoalfather.observabilidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.OffsetDateTime;

/** Uma execução de job registrada pelo {@link MonitorJobs}. */
@Entity
@Table(name = "execucao_job")
public class ExecucaoJob {

    static final int TAMANHO_ERRO = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String job;

    private Integer rodada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Status status;

    @Column(nullable = false)
    private OffsetDateTime inicio;

    private OffsetDateTime fim;

    @Column(name = "duracao_ms")
    private Long duracaoMs;

    @Column(length = TAMANHO_ERRO)
    private String erro;

    protected ExecucaoJob() {
        // JPA
    }

    ExecucaoJob(String job, Integer rodada, OffsetDateTime inicio) {
        this.job = job;
        this.rodada = rodada;
        this.inicio = inicio;
        this.status = Status.EXECUTANDO;
    }

    void concluir(OffsetDateTime fim) {
        terminar(Status.SUCESSO, fim, null);
    }

    void falhar(OffsetDateTime fim, String erro) {
        terminar(Status.FALHA, fim, erro);
    }

    private void terminar(Status status, OffsetDateTime fim, String erro) {
        this.status = status;
        this.fim = fim;
        this.duracaoMs = Duration.between(inicio, fim).toMillis();
        this.erro = erro == null || erro.length() <= TAMANHO_ERRO ? erro : erro.substring(0, TAMANHO_ERRO);
    }

    public Long getId() {
        return id;
    }

    public String getJob() {
        return job;
    }

    public Integer getRodada() {
        return rodada;
    }

    public Status getStatus() {
        return status;
    }

    public OffsetDateTime getInicio() {
        return inicio;
    }

    public OffsetDateTime getFim() {
        return fim;
    }

    public Long getDuracaoMs() {
        return duracaoMs;
    }

    public String getErro() {
        return erro;
    }

    public enum Status {
        EXECUTANDO,
        SUCESSO,
        FALHA
    }
}
