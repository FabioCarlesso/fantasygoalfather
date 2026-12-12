package com.fantasygoalfather.liga;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Sorteio do mata-mata (#29): {@code mata_mata} e {@code mata_mata_vaga}. */
@Repository
class ConsultasMataMata {

    /** Sorteio gravado: a temporada e a rodada inicial que valiam nele. */
    record Sorteio(Long temporadaId, int rodadaInicial, OffsetDateTime sorteadoEm) {
    }

    /** Vaga sorteada: posição na chave, semente e o participante. */
    record VagaSorteada(int posicao, int semente, Long usuarioId) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    ConsultasMataMata(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean sorteado(Long ligaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM mata_mata WHERE liga_id = :liga)",
                liga(ligaId), Boolean.class));
    }

    Optional<Sorteio> sorteio(Long ligaId) {
        return jdbc.query("SELECT temporada_id, rodada_inicial, sorteado_em FROM mata_mata WHERE liga_id = :liga",
                liga(ligaId), (rs, n) -> new Sorteio(rs.getLong("temporada_id"), rs.getInt("rodada_inicial"),
                        rs.getObject("sorteado_em", OffsetDateTime.class))).stream().findFirst();
    }

    /** Vagas na ordem da posição. */
    List<VagaSorteada> vagas(Long ligaId) {
        return jdbc.query("SELECT posicao, semente, usuario_id FROM mata_mata_vaga WHERE liga_id = :liga ORDER BY posicao",
                liga(ligaId), (rs, n) -> new VagaSorteada(rs.getInt("posicao"), rs.getInt("semente"),
                        rs.getLong("usuario_id")));
    }

    void gravar(Long ligaId, Long temporadaId, int rodadaInicial, OffsetDateTime quando, Long adminId,
            List<VagaSorteada> vagas) {
        jdbc.update("""
                INSERT INTO mata_mata (liga_id, temporada_id, rodada_inicial, sorteado_em, sorteado_por)
                VALUES (:liga, :temporada, :rodada, :quando, :admin)
                """, liga(ligaId).addValue("temporada", temporadaId).addValue("rodada", rodadaInicial)
                .addValue("quando", quando).addValue("admin", adminId));
        jdbc.batchUpdate("""
                INSERT INTO mata_mata_vaga (liga_id, posicao, semente, usuario_id)
                VALUES (:liga, :posicao, :semente, :usuario)
                """, vagas.stream().map(v -> liga(ligaId).addValue("posicao", v.posicao())
                .addValue("semente", v.semente()).addValue("usuario", v.usuarioId()))
                .toArray(MapSqlParameterSource[]::new));
    }

    private static MapSqlParameterSource liga(Long ligaId) {
        return new MapSqlParameterSource("liga", ligaId);
    }
}
