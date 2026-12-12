-- Mata-mata (#29): liga eliminatória, uma rodada por fase. Só o sorteio fica gravado; os confrontos e os
-- vencedores saem de time_rodada a cada consulta (como o ranking, V15), então uma correção reprocessada
-- aparece sozinha. As opções (vagas, rodada inicial, chaveamento e desempate) ficam em liga.config.

ALTER TABLE liga DROP CONSTRAINT ck_liga_tipo;
ALTER TABLE liga ADD CONSTRAINT ck_liga_tipo CHECK (tipo IN ('PONTOS_CORRIDOS', 'MATA_MATA'));

-- O sorteio da chave: no máximo um por liga. Depois dele os membros e as opções ficam travados.
CREATE TABLE mata_mata (
    liga_id        BIGINT      PRIMARY KEY REFERENCES liga (id) ON DELETE CASCADE,
    temporada_id   BIGINT      NOT NULL REFERENCES temporada (id),
    rodada_inicial INT         NOT NULL CHECK (rodada_inicial BETWEEN 1 AND 38),
    sorteado_em    TIMESTAMPTZ NOT NULL,
    sorteado_por   BIGINT      REFERENCES usuario (id) ON DELETE SET NULL
);

-- Uma linha por vaga, na ordem da chave: a posição 1 enfrenta a 2, a 3 enfrenta a 4, e assim por diante.
-- A semente (1 = melhor cabeça de chave) é o último critério de desempate.
CREATE TABLE mata_mata_vaga (
    liga_id    BIGINT NOT NULL REFERENCES mata_mata (liga_id) ON DELETE CASCADE,
    posicao    INT    NOT NULL CHECK (posicao >= 1),
    semente    INT    NOT NULL CHECK (semente >= 1),
    usuario_id BIGINT NOT NULL REFERENCES usuario (id),
    PRIMARY KEY (liga_id, posicao),
    CONSTRAINT uq_mata_mata_vaga_usuario UNIQUE (liga_id, usuario_id),
    CONSTRAINT uq_mata_mata_vaga_semente UNIQUE (liga_id, semente)
);
