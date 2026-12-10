-- Observabilidade (#12): histórico das execuções de jobs e controle de alertas já enviados.

-- Uma linha por execução de job (MonitorJobs). O verificador de agenda usa o último início de cada job
-- para avisar quando ele não rodou no horário.
CREATE TABLE execucao_job (
    id          BIGSERIAL    PRIMARY KEY,
    job         VARCHAR(60)  NOT NULL,
    rodada      INT,
    status      VARCHAR(12)  NOT NULL,
    inicio      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    fim         TIMESTAMPTZ,
    duracao_ms  BIGINT,
    erro        VARCHAR(2000),
    CONSTRAINT ck_execucao_job_status CHECK (status IN ('EXECUTANDO', 'SUCESSO', 'FALHA'))
);

CREATE INDEX ix_execucao_job_job_inicio ON execucao_job (job, inicio DESC);

-- Alertas que só podem sair uma vez (cota do dia, atraso de um job, erro repetido).
-- A chave identifica o evento, por exemplo 'cota:2027-01-27'.
CREATE TABLE alerta_enviado (
    chave       VARCHAR(200) PRIMARY KEY,
    enviado_em  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
