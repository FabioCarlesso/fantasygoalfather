-- Arquivo do Cartola 2026 (#15): preço, média, jogos e scouts acumulados de cada atleta no fim da
-- temporada, base dos preços iniciais de 2027. Cada linha pode ser vinculada a um atleta do catálogo;
-- o vínculo também fica em mapeamento_externo (entidade ATLETA, provedor CARTOLA).

CREATE TABLE atleta_cartola_2026 (
    -- atleta_id do Cartola.
    cartola_id        BIGINT PRIMARY KEY,
    apelido           VARCHAR(100)  NOT NULL,
    nome              VARCHAR(150)  NOT NULL,
    -- clube_id e abreviação do Cartola (clubes.csv); o clube interno sai de mapeamento_externo.
    clube_cartola_id  BIGINT,
    clube_abreviacao  VARCHAR(10),
    -- IDs de posição iguais aos do Cartola.
    posicao_id        INTEGER       NOT NULL REFERENCES posicao (id),
    status_cartola_id INTEGER,
    preco             NUMERIC(6, 2) NOT NULL,
    media             NUMERIC(6, 2) NOT NULL,
    variacao          NUMERIC(6, 2) NOT NULL,
    jogos             INTEGER       NOT NULL CHECK (jogos >= 0),
    -- Scouts acumulados na temporada: {"G": 3, "A": 1, "DS": 20, ...}.
    scouts            JSONB         NOT NULL DEFAULT '{}',
    -- Atleta do catálogo vinculado (nulo enquanto pendente).
    atleta_id         BIGINT REFERENCES atleta (id),
    vinculo           VARCHAR(20) CHECK (vinculo IN ('AUTOMATICO', 'MANUAL')),
    CONSTRAINT ck_atleta_cartola_2026_vinculo CHECK ((atleta_id IS NULL) = (vinculo IS NULL))
);

-- Um atleta do catálogo corresponde a no máximo um atleta do Cartola.
CREATE UNIQUE INDEX uq_atleta_cartola_2026_atleta ON atleta_cartola_2026 (atleta_id) WHERE atleta_id IS NOT NULL;
CREATE INDEX ix_atleta_cartola_2026_clube ON atleta_cartola_2026 (clube_cartola_id);
