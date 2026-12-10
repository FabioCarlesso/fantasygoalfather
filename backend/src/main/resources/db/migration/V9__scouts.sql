-- Scouts por atleta e partida (#16), vindos da API-Football (fixtures/players + fixtures/events) ou do ADMIN.
-- Ver "Mapeamento para os scouts do Cartola" em docs/API-FOOTBALL.md.
--
-- Modelagem em duas tabelas:
--   * participacao_partida: UMA linha por atleta × partida, com minutos e entrou_em_campo. Fica separada porque
--     esses dados são do atleta na partida, não de cada scout: numa tabela só, os minutos se repetiriam em
--     cada código e um atleta que entrou sem nenhum scout (ou com tudo zerado) não teria linha.
--   * scout_atleta_partida: uma linha por código de scout com quantidade > 0 (ou 0, quando é uma correção
--     MANUAL que zera o valor da API).
-- Nas duas, origem MANUAL (correção do ADMIN) nunca é sobrescrita nem apagada pela API.

CREATE TABLE participacao_partida (
    atleta_id       BIGINT      NOT NULL REFERENCES atleta (id),
    partida_id      BIGINT      NOT NULL REFERENCES partida (id),
    -- Clube pelo qual o atleta estava relacionado na partida (o atual pode ser outro, após transferência).
    clube_id        BIGINT REFERENCES clube (id),
    -- Nulo quando o fornecedor não informa (reserva que não entrou vem sem minutos na API).
    minutos         INTEGER CHECK (minutos >= 0),
    entrou_em_campo BOOLEAN     NOT NULL,
    origem          VARCHAR(10) NOT NULL CHECK (origem IN ('API', 'MANUAL')),
    atualizado_em   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (atleta_id, partida_id)
);

CREATE INDEX ix_participacao_partida_partida ON participacao_partida (partida_id);

CREATE TABLE scout_atleta_partida (
    atleta_id     BIGINT      NOT NULL,
    partida_id    BIGINT      NOT NULL,
    codigo        VARCHAR(5)  NOT NULL,
    quantidade    INTEGER     NOT NULL CHECK (quantidade >= 0),
    origem        VARCHAR(10) NOT NULL CHECK (origem IN ('API', 'MANUAL')),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (atleta_id, partida_id, codigo),
    CONSTRAINT fk_scout_participacao FOREIGN KEY (atleta_id, partida_id)
        REFERENCES participacao_partida (atleta_id, partida_id)
);

CREATE INDEX ix_scout_atleta_partida_partida ON scout_atleta_partida (partida_id);

-- Estado da busca das estatísticas de cada partida: garante no máximo 2 buscas de partida encerrada
-- (~2 h após o fim e a confirmação no dia seguinte); depois disso (definitiva) só o cache é lido.
CREATE TABLE ingestao_partida (
    partida_id        BIGINT PRIMARY KEY REFERENCES partida (id),
    buscas            INTEGER     NOT NULL DEFAULT 0 CHECK (buscas >= 0),
    ultima_busca      TIMESTAMPTZ,
    definitiva        BOOLEAN     NOT NULL DEFAULT FALSE,
    -- Última conversão do cache em scouts.
    convertida_em     TIMESTAMPTZ,
    -- O placar indica gol contra, mas os eventos (fixtures/events) ainda não estão no cache: falta o GC.
    eventos_pendentes BOOLEAN     NOT NULL DEFAULT FALSE
);
