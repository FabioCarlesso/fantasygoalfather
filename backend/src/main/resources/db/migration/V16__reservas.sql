-- Reservas por posição (#55): um reserva por posição de jogador (GOL, LAT, ZAG, MEI, ATA), que entra no lugar do
-- titular da mesma posição que não entrou em campo (docs/REGRAS.md §1). Não entram no custo da escalação nem no
-- patrimônio: só valem os pontos, quando substituem.
CREATE TABLE escalacao_reserva (
    escalacao_id BIGINT NOT NULL REFERENCES escalacao (id) ON DELETE CASCADE,
    atleta_id    BIGINT NOT NULL REFERENCES atleta (id),
    -- Titular que o reserva substituiu, gravado na consolidação (nulo: não entrou).
    substituiu_id BIGINT REFERENCES atleta (id),
    PRIMARY KEY (escalacao_id, atleta_id)
);

CREATE INDEX ix_escalacao_reserva_atleta ON escalacao_reserva (atleta_id);

-- Liga ou desliga as reservas na temporada (decisão do grupo, #5). Desligadas: a escalação recusa reservas e a
-- consolidação ignora as que já estiverem salvas.
ALTER TABLE config_jogo ADD COLUMN reservas BOOLEAN NOT NULL DEFAULT TRUE;
