package com.fantasygoalfather.rodada;

import com.fantasygoalfather.rodada.CicloRepositorio.RodadaInfo;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Suspensão automática por cartões (decisão de 10/12/2026, docs/REGRAS.md §1), calculada na consolidação com os
 * scouts CA/CV gravados (API e correções do ADMIN):
 * <ul>
 *   <li><b>Vermelho:</b> CV numa partida da rodada consolidada suspende para a rodada seguinte. Os amarelos da
 *   partida em que o atleta foi expulso não entram na contagem (o segundo amarelo vira vermelho).</li>
 *   <li><b>Amarelos:</b> soma dos CA da temporada desde a última suspensão por amarelos (exclusive a rodada de
 *   origem dela). Ao atingir {@code config_jogo.amarelos_para_suspensao} (padrão 3, como na Série A), suspende
 *   para a rodada seguinte e a contagem recomeça do zero. Só é conferido para quem levou amarelo na rodada.</li>
 *   <li>Partidas fora da janela também contam: o cartão foi recebido de verdade. Uma partida da rodada jogada
 *   depois da consolidação entra na contagem da consolidação seguinte (os amarelos dela; um vermelho dela não
 *   gera suspensão automática, fica com o ADMIN).</li>
 * </ul>
 * O status do atleta ({@code SUSPENSO}, origem {@code AUTOMATICO}) é aplicado na abertura da rodada em que ele
 * cumpre a suspensão e volta a {@code PROVAVEL} na abertura da seguinte. Status {@code MANUAL} do ADMIN vale só na
 * rodada em que foi dado: aqui nunca é alterado, mas o ciclo o devolve ao automático na abertura da seguinte, antes
 * de aplicar as suspensões (então o suspenso aparece mesmo se o ADMIN tinha corrigido o status antes).
 */
@Service
class SuspensaoService {

    private static final Logger log = LoggerFactory.getLogger(SuspensaoService.class);

    private final NamedParameterJdbcTemplate jdbc;

    SuspensaoService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Grava as suspensões geradas na rodada {@code consolidada}, a cumprir na {@code proxima}. Idempotente.
     *
     * @return suspensões novas
     */
    int calcular(RodadaInfo consolidada, RodadaInfo proxima, int amarelosParaSuspensao, Instant agora) {
        MapSqlParameterSource p = new MapSqlParameterSource("consolidada", consolidada.id())
                .addValue("proxima", proxima.id())
                .addValue("temporada", consolidada.temporadaId())
                .addValue("numero", consolidada.numero())
                .addValue("limite", amarelosParaSuspensao)
                .addValue("agora", CicloRepositorio.offset(agora));
        int vermelhos = jdbc.update("""
                INSERT INTO suspensao_atleta (atleta_id, rodada_id, rodada_origem_id, motivo, criado_em)
                SELECT DISTINCT s.atleta_id, :proxima, :consolidada, 'CV', :agora
                FROM scout_atleta_partida s
                JOIN partida p ON p.id = s.partida_id
                WHERE p.rodada_id = :consolidada AND s.codigo = 'CV' AND s.quantidade > 0
                ON CONFLICT (atleta_id, rodada_id) DO NOTHING
                """, p);
        int amarelos = jdbc.update("""
                WITH base AS (
                    SELECT su.atleta_id, MAX(ro.numero) AS ultima
                    FROM suspensao_atleta su JOIN rodada ro ON ro.id = su.rodada_origem_id
                    WHERE su.motivo = 'AMARELOS' AND ro.temporada_id = :temporada AND ro.numero < :numero
                    GROUP BY su.atleta_id
                ),
                candidatos AS (
                    SELECT DISTINCT s.atleta_id FROM scout_atleta_partida s
                    JOIN partida p ON p.id = s.partida_id
                    WHERE p.rodada_id = :consolidada AND s.codigo = 'CA' AND s.quantidade > 0
                ),
                contagem AS (
                    SELECT s.atleta_id, SUM(s.quantidade) AS amarelos
                    FROM scout_atleta_partida s
                    JOIN candidatos c ON c.atleta_id = s.atleta_id
                    JOIN partida p ON p.id = s.partida_id
                    JOIN rodada r ON r.id = p.rodada_id
                    LEFT JOIN base b ON b.atleta_id = s.atleta_id
                    WHERE s.codigo = 'CA' AND s.quantidade > 0 AND r.temporada_id = :temporada
                      AND r.numero <= :numero AND r.numero > COALESCE(b.ultima, 0)
                      AND NOT EXISTS (SELECT 1 FROM scout_atleta_partida cv
                                      WHERE cv.atleta_id = s.atleta_id AND cv.partida_id = s.partida_id
                                        AND cv.codigo = 'CV' AND cv.quantidade > 0)
                    GROUP BY s.atleta_id
                )
                INSERT INTO suspensao_atleta (atleta_id, rodada_id, rodada_origem_id, motivo, amarelos, criado_em)
                SELECT atleta_id, :proxima, :consolidada, 'AMARELOS', amarelos, :agora
                FROM contagem WHERE amarelos >= :limite
                ON CONFLICT (atleta_id, rodada_id) DO NOTHING
                """, p);
        if (vermelhos + amarelos > 0) {
            log.info("Rodada {}: {} suspensos por vermelho e {} por amarelos para a rodada {}", consolidada.numero(),
                    vermelhos, amarelos, proxima.numero());
        }
        return vermelhos + amarelos;
    }

    /**
     * Refaz as suspensões geradas na rodada {@code consolidada} (reprocessamento): apaga as de antes e calcula de
     * novo com os cartões corrigidos. Não muda o status dos atletas ({@link #aplicarStatus}).
     */
    int recalcular(RodadaInfo consolidada, RodadaInfo proxima, int amarelosParaSuspensao, Instant agora) {
        jdbc.update("DELETE FROM suspensao_atleta WHERE rodada_origem_id = :consolidada",
                new MapSqlParameterSource("consolidada", consolidada.id()));
        return calcular(consolidada, proxima, amarelosParaSuspensao, agora);
    }

    /**
     * Status dos atletas para o mercado da {@code rodada} (a que está abrindo): suspensos nela viram
     * {@code SUSPENSO}; suspensos automáticos que já cumpriram voltam a {@code PROVAVEL}. Só origem
     * {@code AUTOMATICO}. Idempotente.
     *
     * @return quantos deixaram de estar suspensos
     */
    int aplicarStatus(long rodadaId) {
        MapSqlParameterSource p = new MapSqlParameterSource("rodada", rodadaId);
        int liberados = jdbc.update("""
                UPDATE atleta a SET status = 'PROVAVEL'
                WHERE a.status = 'SUSPENSO' AND a.status_origem = 'AUTOMATICO'
                  AND NOT EXISTS (SELECT 1 FROM suspensao_atleta s WHERE s.atleta_id = a.id AND s.rodada_id = :rodada)
                """, p);
        int suspensos = jdbc.update("""
                UPDATE atleta a SET status = 'SUSPENSO'
                WHERE a.status_origem = 'AUTOMATICO' AND a.status <> 'SUSPENSO'
                  AND EXISTS (SELECT 1 FROM suspensao_atleta s WHERE s.atleta_id = a.id AND s.rodada_id = :rodada)
                """, p);
        if (liberados + suspensos > 0) {
            log.info("Status de suspensão aplicado: {} suspensos, {} liberados", suspensos, liberados);
        }
        return liberados;
    }
}
