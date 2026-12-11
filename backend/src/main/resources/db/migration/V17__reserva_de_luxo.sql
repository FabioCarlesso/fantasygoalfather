-- Reserva de luxo (#33): um dos reservas da escalação, que entra no lugar do titular da posição que pontuou menos
-- que ele mesmo quando o titular jogou (docs/REGRAS.md §1.2). No máximo um por escalação.
ALTER TABLE escalacao_reserva ADD COLUMN luxo BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX ux_escalacao_reserva_luxo ON escalacao_reserva (escalacao_id) WHERE luxo;

-- Liga ou desliga a reserva de luxo na temporada (decisão do grupo, #5). Só vale com as reservas ligadas.
ALTER TABLE config_jogo ADD COLUMN reserva_luxo BOOLEAN NOT NULL DEFAULT TRUE;
