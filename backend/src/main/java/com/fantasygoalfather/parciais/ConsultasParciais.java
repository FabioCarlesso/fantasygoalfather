package com.fantasygoalfather.parciais;

import com.fantasygoalfather.catalogo.StatusPartida;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Consultas SQL das parciais. */
@Repository
class ConsultasParciais {

    private final NamedParameterJdbcTemplate jdbc;

    ConsultasParciais(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record PartidaRodada(long id, long casaId, String casa, long visitanteId, String visitante, Integer placarCasa,
            Integer placarVisitante, Instant dataHora, StatusPartida status) {

        boolean venceu(Long clubeId) {
            if (clubeId == null || status != StatusPartida.ENCERRADA || placarCasa == null
                    || placarVisitante == null) {
                return false;
            }
            return clubeId == casaId ? placarCasa > placarVisitante
                    : clubeId == visitanteId && placarVisitante > placarCasa;
        }
    }

    /** Partidas da rodada, pela data. */
    List<PartidaRodada> partidas(Long rodadaId) {
        return jdbc.query("""
                SELECT p.id, p.clube_casa_id, cc.abreviacao AS casa, p.clube_visitante_id,
                       cv.abreviacao AS visitante, p.placar_casa, p.placar_visitante, p.data_hora, p.status
                FROM partida p
                JOIN clube cc ON cc.id = p.clube_casa_id
                JOIN clube cv ON cv.id = p.clube_visitante_id
                WHERE p.rodada_id = :rodada
                ORDER BY p.data_hora NULLS LAST, p.id
                """, new MapSqlParameterSource("rodada", rodadaId), (rs, n) -> {
            OffsetDateTime data = rs.getObject("data_hora", OffsetDateTime.class);
            return new PartidaRodada(rs.getLong("id"), rs.getLong("clube_casa_id"), rs.getString("casa"),
                    rs.getLong("clube_visitante_id"), rs.getString("visitante"),
                    rs.getObject("placar_casa", Integer.class), rs.getObject("placar_visitante", Integer.class),
                    data == null ? null : data.toInstant(), StatusPartida.valueOf(rs.getString("status")));
        });
    }

    /** Dados do atleta no catálogo; {@code noMercado}: tem linha em {@code atleta_rodada}, então pontua na rodada. */
    record AtletaCatalogo(long id, String apelido, String posicao, Long clubeId, String clube, boolean noMercado) {
    }

    private static final String ATLETA = """
            a.id, a.apelido, p.codigo AS posicao, a.clube_id, c.abreviacao AS clube,
            ar.atleta_id IS NOT NULL AS no_mercado
            """;

    private static final String ATLETA_JOINS = """
            JOIN posicao p ON p.id = a.posicao_id
            LEFT JOIN clube c ON c.id = a.clube_id
            LEFT JOIN atleta_rodada ar ON ar.atleta_id = a.id AND ar.rodada_id = :rodada
            """;

    private static AtletaCatalogo atleta(ResultSet rs) throws SQLException {
        return new AtletaCatalogo(rs.getLong("id"), rs.getString("apelido"), rs.getString("posicao"),
                rs.getObject("clube_id", Long.class), rs.getString("clube"), rs.getBoolean("no_mercado"));
    }

    /** Pontos gravados pela apuração, parciais ou finais. */
    record Pontuacao(AtletaCatalogo atleta, long partidaId, Long clubeId, BigDecimal pontos, boolean jogou,
            boolean foraDaJanela) {
    }

    List<Pontuacao> pontuacoes(Long rodadaId) {
        return jdbc.query("SELECT " + ATLETA + """
                , pa.partida_id, pa.clube_id AS clube_partida, pa.pontos, pa.jogou, pa.fora_da_janela
                FROM pontuacao_atleta_rodada pa
                JOIN atleta a ON a.id = pa.atleta_id
                """ + ATLETA_JOINS + """
                WHERE pa.rodada_id = :rodada
                ORDER BY pa.pontos DESC, a.apelido, a.id
                """, new MapSqlParameterSource("rodada", rodadaId), (rs, n) -> new Pontuacao(atleta(rs),
                rs.getLong("partida_id"), rs.getObject("clube_partida", Long.class), rs.getBigDecimal("pontos"),
                rs.getBoolean("jogou"), rs.getBoolean("fora_da_janela")));
    }

    /**
     * Atleta escalado por um time; {@code reserva}: está no banco de reservas (#55); {@code luxo}: é o reserva de
     * luxo (#33), com a reserva de luxo ligada na temporada.
     */
    record Escalado(long timeId, String esquema, Long capitaoId, AtletaCatalogo atleta, boolean reserva,
            boolean luxo) {
    }

    /**
     * Atletas escalados na rodada, por time: os titulares na ordem das posições e depois os reservas (só se as
     * reservas estão ligadas na temporada). Só use com o mercado da rodada fechado.
     */
    Map<Long, List<Escalado>> escalados(Long rodadaId) {
        Map<Long, List<Escalado>> porTime = new HashMap<>();
        jdbc.query("SELECT e.time_id, es.codigo AS esquema, e.capitao_id, ea.reserva, ea.luxo, " + ATLETA + """
                FROM escalacao e
                JOIN esquema es ON es.id = e.esquema_id
                JOIN (SELECT escalacao_id, atleta_id, FALSE AS reserva, FALSE AS luxo FROM escalacao_atleta
                      UNION ALL
                      SELECT er.escalacao_id, er.atleta_id, TRUE, er.luxo AND cj.reserva_luxo FROM escalacao_reserva er
                      JOIN escalacao e2 ON e2.id = er.escalacao_id
                      JOIN rodada r2 ON r2.id = e2.rodada_id
                      JOIN config_jogo cj ON cj.temporada_id = r2.temporada_id AND cj.reservas) ea
                    ON ea.escalacao_id = e.id
                JOIN atleta a ON a.id = ea.atleta_id
                """ + ATLETA_JOINS + """
                WHERE e.rodada_id = :rodada
                ORDER BY ea.reserva, p.id, a.apelido, a.id
                """, new MapSqlParameterSource("rodada", rodadaId), rs -> {
            Escalado e = new Escalado(rs.getLong("time_id"), rs.getString("esquema"),
                    rs.getObject("capitao_id", Long.class), atleta(rs), rs.getBoolean("reserva"), rs.getBoolean("luxo"));
            porTime.computeIfAbsent(e.timeId(), t -> new ArrayList<>()).add(e);
        });
        return porTime;
    }

    /** Pontos finais do time na rodada, se consolidada. */
    Optional<BigDecimal> pontosFinais(Long timeId, Long rodadaId) {
        return jdbc.queryForList("SELECT pontos FROM time_rodada WHERE time_id = :time AND rodada_id = :rodada",
                new MapSqlParameterSource("time", timeId).addValue("rodada", rodadaId), BigDecimal.class).stream()
                .findFirst();
    }

    Optional<Long> ultimaConsolidada(Long temporadaId) {
        return jdbc.queryForList("""
                SELECT id FROM rodada WHERE temporada_id = :temporada AND status = 'CONSOLIDADA'
                ORDER BY numero DESC LIMIT 1
                """, new MapSqlParameterSource("temporada", temporadaId), Long.class).stream().findFirst();
    }
}
