package com.fantasygoalfather.liga;

import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.CalculadoraRanking.Resultado;
import com.fantasygoalfather.liga.LigaDtos.AtletaPontosDto;
import com.fantasygoalfather.liga.LigaDtos.MaisEscaladoDto;
import com.fantasygoalfather.liga.LigaDtos.MembroDto;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Consultas SQL das ligas: membros, resultados para o ranking e destaques da rodada. */
@Repository
class ConsultasLiga {

    private final NamedParameterJdbcTemplate jdbc;

    ConsultasLiga(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Inclui o usuário na liga; se ele já é membro, não faz nada. */
    void incluir(Long ligaId, Long usuarioId, OffsetDateTime quando) {
        jdbc.update("""
                INSERT INTO liga_membro (liga_id, usuario_id, entrou_em) VALUES (:liga, :usuario, :quando)
                ON CONFLICT (liga_id, usuario_id) DO NOTHING
                """, membro(ligaId, usuarioId).addValue("quando", quando));
    }

    void remover(Long ligaId, Long usuarioId) {
        jdbc.update("DELETE FROM liga_membro WHERE liga_id = :liga AND usuario_id = :usuario",
                membro(ligaId, usuarioId));
    }

    boolean ehMembro(Long ligaId, Long usuarioId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM liga_membro WHERE liga_id = :liga AND usuario_id = :usuario)",
                membro(ligaId, usuarioId), Boolean.class));
    }

    int contarMembros(Long ligaId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM liga_membro WHERE liga_id = :liga",
                new MapSqlParameterSource("liga", ligaId), Integer.class);
        return n == null ? 0 : n;
    }

    List<MembroDto> membros(Long ligaId) {
        return jdbc.query("""
                SELECT u.id, u.nome, t.id AS time_id, t.nome AS time_nome, m.entrou_em
                FROM liga_membro m
                JOIN usuario u ON u.id = m.usuario_id
                LEFT JOIN time t ON t.usuario_id = u.id
                WHERE m.liga_id = :liga
                ORDER BY u.nome, u.id
                """, new MapSqlParameterSource("liga", ligaId),
                (rs, n) -> new MembroDto(rs.getLong("id"), rs.getString("nome"), rs.getObject("time_id", Long.class),
                        rs.getString("time_nome"), rs.getObject("entrou_em", OffsetDateTime.class)));
    }

    /** Números das rodadas consolidadas da temporada, em ordem. */
    List<Integer> rodadasConsolidadas(Long temporadaId) {
        return jdbc.queryForList("""
                SELECT numero FROM rodada WHERE temporada_id = :temporada AND status = 'CONSOLIDADA' ORDER BY numero
                """, new MapSqlParameterSource("temporada", temporadaId), Integer.class);
    }

    /** Data do 1º jogo de cada rodada da temporada que já tem jogo marcado (#28: define o mês da rodada). */
    Map<Integer, OffsetDateTime> primeiroJogoPorRodada(Long temporadaId) {
        Map<Integer, OffsetDateTime> datas = new HashMap<>();
        jdbc.query("""
                SELECT r.numero, MIN(p.data_hora) AS inicio
                FROM rodada r
                JOIN partida p ON p.rodada_id = r.id
                WHERE r.temporada_id = :temporada AND p.data_hora IS NOT NULL
                GROUP BY r.numero
                """, new MapSqlParameterSource("temporada", temporadaId),
                rs -> {
                    datas.put(rs.getInt("numero"), rs.getObject("inicio", OffsetDateTime.class));
                });
        return datas;
    }

    /** Todos os membros da liga com os resultados das rodadas consolidadas da temporada. */
    List<Participante> participantes(Long ligaId, Long temporadaId, BigDecimal cartoletasIniciais) {
        Map<Long, NavigableMap<Integer, Resultado>> porTime = new HashMap<>();
        jdbc.query("""
                SELECT tr.time_id, r.numero, tr.pontos, tr.patrimonio
                FROM time_rodada tr
                JOIN rodada r ON r.id = tr.rodada_id
                JOIN time t ON t.id = tr.time_id
                JOIN liga_membro m ON m.usuario_id = t.usuario_id AND m.liga_id = :liga
                WHERE r.temporada_id = :temporada AND r.status = 'CONSOLIDADA'
                """, new MapSqlParameterSource("liga", ligaId).addValue("temporada", temporadaId), rs -> {
                    porTime.computeIfAbsent(rs.getLong("time_id"), k -> new TreeMap<>()).put(rs.getInt("numero"),
                            new Resultado(rs.getBigDecimal("pontos"), rs.getBigDecimal("patrimonio")));
                });
        return membros(ligaId).stream()
                .map(m -> new Participante(m.usuarioId(), m.nome(), m.timeId(), m.time(),
                        m.timeId() == null ? null : cartoletasIniciais,
                        porTime.getOrDefault(m.timeId(), new TreeMap<>())))
                .toList();
    }

    /** Times com escalação na rodada. */
    Set<Long> timesEscalados(Long temporadaId, int rodada) {
        return new HashSet<>(jdbc.queryForList("""
                SELECT e.time_id FROM escalacao e JOIN rodada r ON r.id = e.rodada_id
                WHERE r.temporada_id = :temporada AND r.numero = :rodada
                """, new MapSqlParameterSource("temporada", temporadaId).addValue("rodada", rodada), Long.class));
    }

    /** Atleta (ou técnico) com mais pontos na rodada. */
    Optional<AtletaPontosDto> maiorPontuador(Long rodadaId) {
        return jdbc.query("""
                SELECT a.id, a.apelido, po.codigo, c.abreviacao, p.pontos
                FROM pontuacao_atleta_rodada p
                JOIN atleta a ON a.id = p.atleta_id
                JOIN posicao po ON po.id = a.posicao_id
                LEFT JOIN clube c ON c.id = p.clube_id
                WHERE p.rodada_id = :rodada
                ORDER BY p.pontos DESC, a.apelido, a.id LIMIT 1
                """, new MapSqlParameterSource("rodada", rodadaId),
                (rs, n) -> new AtletaPontosDto(rs.getLong("id"), rs.getString("apelido"), rs.getString("codigo"),
                        rs.getString("abreviacao"), rs.getBigDecimal("pontos"))).stream().findFirst();
    }

    /** Atletas mais escalados pelos membros da liga na rodada. Só chame com o mercado dela fechado. */
    List<MaisEscaladoDto> maisEscalados(Long ligaId, Long rodadaId, int limite) {
        return jdbc.query("""
                SELECT a.id, a.apelido, po.codigo, c.abreviacao, COUNT(*) AS times
                FROM escalacao e
                JOIN time t ON t.id = e.time_id
                JOIN liga_membro m ON m.usuario_id = t.usuario_id AND m.liga_id = :liga
                JOIN escalacao_atleta ea ON ea.escalacao_id = e.id
                JOIN atleta a ON a.id = ea.atleta_id
                JOIN posicao po ON po.id = a.posicao_id
                LEFT JOIN clube c ON c.id = a.clube_id
                WHERE e.rodada_id = :rodada
                GROUP BY a.id, a.apelido, po.codigo, c.abreviacao
                ORDER BY times DESC, a.apelido, a.id LIMIT :limite
                """, new MapSqlParameterSource("liga", ligaId).addValue("rodada", rodadaId)
                .addValue("limite", limite),
                (rs, n) -> new MaisEscaladoDto(rs.getLong("id"), rs.getString("apelido"), rs.getString("codigo"),
                        rs.getString("abreviacao"), rs.getInt("times")));
    }

    private static MapSqlParameterSource membro(Long ligaId, Long usuarioId) {
        return new MapSqlParameterSource("liga", ligaId).addValue("usuario", usuarioId);
    }
}
