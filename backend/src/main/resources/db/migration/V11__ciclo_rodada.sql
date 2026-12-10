-- Ciclo da rodada (#18): ABERTO → FECHADO → EM_APURACAO → CONSOLIDADA → próxima rodada ABERTO.
-- Ver "Ciclo da rodada" em backend/README.md e docs/OPERACAO.md.

-- Trava do ShedLock: os jobs do ciclo rodam uma vez só, mesmo com mais de uma instância do backend.
-- Formato exigido pelo shedlock-provider-jdbc-template (Postgres).
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP    NOT NULL,
    locked_at  TIMESTAMP    NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);

-- Marcos do ciclo de cada rodada. O status fica em rodada.status; aqui ficam os horários de cada passo, que
-- também servem para retomar um passo interrompido (ex.: rodada anterior consolidada, mas a abertura desta
-- ainda não terminou: aberta_em nulo).
CREATE TABLE ciclo_rodada (
    rodada_id            BIGINT PRIMARY KEY REFERENCES rodada (id) ON DELETE CASCADE,
    -- Mercado aberto pelo ciclo (preços da rodada criados e CicloTimes.abrirRodada chamado). Nulo na rodada 1,
    -- cujos preços vêm de POST /api/admin/mercado/precos-iniciais.
    aberta_em            TIMESTAMPTZ,
    fechada_em           TIMESTAMPTZ,
    apuracao_iniciada_em TIMESTAMPTZ,
    ultima_apuracao_em   TIMESTAMPTZ,
    consolidada_em       TIMESTAMPTZ
);

-- Pontos de cada atleta (e técnico) na rodada, recalculados a cada apuração a partir dos scouts gravados.
-- Durante a rodada são as parciais (parcial = TRUE, lidas pelas parciais ao vivo, #25); na consolidação viram
-- os pontos finais (parcial = FALSE) e são copiados para atleta_rodada.pontos.
CREATE TABLE pontuacao_atleta_rodada (
    rodada_id     BIGINT        NOT NULL REFERENCES rodada (id) ON DELETE CASCADE,
    atleta_id     BIGINT        NOT NULL REFERENCES atleta (id) ON DELETE CASCADE,
    -- Partida da rodada em que o atleta pontuou (a primeira, se o clube teve duas) e o clube por quem jogou.
    partida_id    BIGINT        NOT NULL REFERENCES partida (id) ON DELETE CASCADE,
    clube_id      BIGINT REFERENCES clube (id),
    pontos        NUMERIC(6, 2) NOT NULL,
    -- Conta na média e nos jogos: o atleta entrou em campo (técnico: o clube jogou) numa partida que vale para
    -- a rodada. Cartão no banco pontua, mas não conta como jogo.
    jogou         BOOLEAN       NOT NULL,
    -- A partida está fora da janela da rodada (adiada, cancelada, antecipada ou remarcada para depois).
    fora_da_janela BOOLEAN      NOT NULL DEFAULT FALSE,
    parcial       BOOLEAN       NOT NULL DEFAULT TRUE,
    atualizado_em TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (rodada_id, atleta_id)
);

CREATE INDEX ix_pontuacao_atleta_rodada_atleta ON pontuacao_atleta_rodada (atleta_id);

-- Suspensões automáticas, calculadas na consolidação pelos cartões (decisão de 10/12/2026, docs/REGRAS.md):
-- CV suspende para a rodada seguinte; atingir config_jogo.amarelos_para_suspensao amarelos também, e zera a
-- contagem (os amarelos contam a partir da rodada de origem da última suspensão por amarelos).
CREATE TABLE suspensao_atleta (
    atleta_id        BIGINT      NOT NULL REFERENCES atleta (id) ON DELETE CASCADE,
    -- Rodada em que o atleta cumpre a suspensão.
    rodada_id        BIGINT      NOT NULL REFERENCES rodada (id) ON DELETE CASCADE,
    -- Rodada consolidada em que levou o vermelho ou completou os amarelos.
    rodada_origem_id BIGINT      NOT NULL REFERENCES rodada (id) ON DELETE CASCADE,
    motivo           VARCHAR(10) NOT NULL CHECK (motivo IN ('CV', 'AMARELOS')),
    -- Amarelos acumulados na hora da suspensão (motivo AMARELOS).
    amarelos         INTEGER,
    criado_em        TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (atleta_id, rodada_id)
);

CREATE INDEX ix_suspensao_atleta_rodada ON suspensao_atleta (rodada_id);

-- Amarelos que suspendem o atleta para a rodada seguinte. Série A do Brasileirão: 3 (a cada série de três
-- cartões amarelos, o jogador cumpre uma partida de suspensão).
ALTER TABLE config_jogo
    ADD COLUMN amarelos_para_suspensao INTEGER NOT NULL DEFAULT 3 CHECK (amarelos_para_suspensao >= 1);
