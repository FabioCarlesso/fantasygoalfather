package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.escalacao.EscalacaoDtos.AtletaEscaladoDto;
import com.fantasygoalfather.escalacao.EscalacaoDtos.ReservaDto;
import java.math.BigDecimal;
import java.sql.Types;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Consultas SQL de times e escalações (patrimônio, atletas escalados e o resultado por rodada). */
@Repository
class ConsultasEscalacao {

    private final NamedParameterJdbcTemplate jdbc;

    ConsultasEscalacao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Patrimônio gravado na consolidação de uma rodada. */
    record PatrimonioGravado(BigDecimal patrimonio, int rodada) {
    }

    /**
     * Patrimônio gravado na última rodada consolidada da temporada antes da rodada {@code numero}, com o número dela;
     * vazio se o time ainda não tem rodada consolidada na temporada (vale então {@code cartoletas_iniciais}).
     */
    Optional<PatrimonioGravado> patrimonioGravadoAntes(Long timeId, Long temporadaId, int numero) {
        return jdbc.query("""
                SELECT tr.patrimonio, r.numero FROM time_rodada tr
                JOIN rodada r ON r.id = tr.rodada_id
                WHERE tr.time_id = :time AND r.temporada_id = :temporada AND r.numero < :numero
                ORDER BY r.numero DESC LIMIT 1
                """, new MapSqlParameterSource("time", timeId).addValue("temporada", temporadaId)
                .addValue("numero", numero),
                (rs, i) -> new PatrimonioGravado(rs.getBigDecimal("patrimonio"), rs.getInt("numero")))
                .stream().findFirst();
    }

    /** Soma dos créditos de patrimônio (#64) não estornados que valem a partir de uma rodada em (depoisDe, ate]. */
    BigDecimal creditos(Long temporadaId, int depoisDe, int ate) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(valor), 0) FROM credito_patrimonio
                WHERE temporada_id = :temporada AND estornado_em IS NULL
                  AND rodada_numero > :depoisDe AND rodada_numero <= :ate
                """, new MapSqlParameterSource("temporada", temporadaId).addValue("depoisDe", depoisDe)
                .addValue("ate", ate), BigDecimal.class);
    }

    /** Pontos do time na rodada, se já consolidada. */
    Optional<BigDecimal> pontos(Long timeId, Long rodadaId) {
        List<BigDecimal> valores = jdbc.queryForList(
                "SELECT pontos FROM time_rodada WHERE time_id = :time AND rodada_id = :rodada",
                new MapSqlParameterSource("time", timeId).addValue("rodada", rodadaId), BigDecimal.class);
        return valores.stream().findFirst();
    }

    /** Dados dos atletas para a validação (sem o preço, que vem do mercado). */
    Map<Long, AtletaBase> atletas(Collection<Long> ids) {
        Map<Long, AtletaBase> atletas = new HashMap<>();
        if (ids.isEmpty()) {
            return atletas;
        }
        jdbc.query("""
                SELECT a.id, a.apelido, p.codigo AS posicao, a.clube_id, a.status
                FROM atleta a JOIN posicao p ON p.id = a.posicao_id
                WHERE a.id IN (:ids)
                """, new MapSqlParameterSource("ids", ids), rs -> {
            atletas.put(rs.getLong("id"), new AtletaBase(rs.getLong("id"), rs.getString("apelido"),
                    rs.getString("posicao"), rs.getObject("clube_id") != null,
                    StatusAtleta.valueOf(rs.getString("status"))));
        });
        return atletas;
    }

    record AtletaBase(Long id, String apelido, String posicao, boolean temClube, StatusAtleta status) {
    }

    /** Atletas da escalação, na ordem GOL, LAT, ZAG, MEI, ATA, TEC, com os pontos feitos na rodada. */
    List<AtletaEscaladoDto> atletasEscalados(Long escalacaoId, Long rodadaId, Long capitaoId) {
        return jdbc.query("""
                SELECT a.id, a.apelido, a.foto_url, a.status, p.codigo AS posicao, ea.preco_compra, ar.pontos,
                       c.id AS clube_id, c.nome AS clube_nome, c.abreviacao AS clube_abreviacao,
                       c.escudo_url AS clube_escudo
                FROM escalacao_atleta ea
                JOIN atleta a ON a.id = ea.atleta_id
                JOIN posicao p ON p.id = a.posicao_id
                LEFT JOIN clube c ON c.id = a.clube_id
                LEFT JOIN atleta_rodada ar ON ar.atleta_id = a.id AND ar.rodada_id = :rodada
                WHERE ea.escalacao_id = :escalacao
                ORDER BY p.id, a.apelido, a.id
                """, new MapSqlParameterSource("escalacao", escalacaoId).addValue("rodada", rodadaId),
                (rs, n) -> {
                    Long clubeId = rs.getObject("clube_id", Long.class);
                    ClubeDto clube = clubeId == null ? null : new ClubeDto(clubeId, rs.getString("clube_nome"),
                            rs.getString("clube_abreviacao"), rs.getString("clube_escudo"));
                    long id = rs.getLong("id");
                    return new AtletaEscaladoDto(id, rs.getString("apelido"), rs.getString("posicao"), clube,
                            StatusAtleta.valueOf(rs.getString("status")), rs.getString("foto_url"),
                            rs.getBigDecimal("preco_compra"), rs.getBigDecimal("pontos"),
                            capitaoId != null && capitaoId == id);
                });
    }

    /** Reservas da escalação, na ordem das posições, com o preço e os pontos na rodada. */
    List<ReservaDto> reservas(Long escalacaoId, Long rodadaId) {
        return jdbc.query("""
                SELECT a.id, a.apelido, a.foto_url, a.status, p.codigo AS posicao, ar.preco, ar.pontos,
                       er.substituiu_id, er.luxo, c.id AS clube_id, c.nome AS clube_nome, c.abreviacao AS clube_abreviacao,
                       c.escudo_url AS clube_escudo
                FROM escalacao_reserva er
                JOIN atleta a ON a.id = er.atleta_id
                JOIN posicao p ON p.id = a.posicao_id
                LEFT JOIN clube c ON c.id = a.clube_id
                LEFT JOIN atleta_rodada ar ON ar.atleta_id = a.id AND ar.rodada_id = :rodada
                WHERE er.escalacao_id = :escalacao
                ORDER BY p.id, a.apelido, a.id
                """, new MapSqlParameterSource("escalacao", escalacaoId).addValue("rodada", rodadaId),
                (rs, n) -> {
                    Long clubeId = rs.getObject("clube_id", Long.class);
                    ClubeDto clube = clubeId == null ? null : new ClubeDto(clubeId, rs.getString("clube_nome"),
                            rs.getString("clube_abreviacao"), rs.getString("clube_escudo"));
                    return new ReservaDto(rs.getLong("id"), rs.getString("apelido"), rs.getString("posicao"), clube,
                            StatusAtleta.valueOf(rs.getString("status")), rs.getString("foto_url"),
                            rs.getBigDecimal("preco"), rs.getBigDecimal("pontos"),
                            rs.getObject("substituiu_id", Long.class), rs.getBoolean("luxo"));
                });
    }

    /**
     * Atleta escalado na rodada, para a consolidação.
     *
     * @param posicao código da posição
     * @param jogou entrou em campo numa partida que vale ({@code pontuacao_atleta_rodada.jogou})
     */
    record LinhaConsolidacao(Long timeId, Long capitaoId, Long atletaId, BigDecimal precoCompra, BigDecimal pontos,
            BigDecimal precoProxima, String posicao, boolean jogou) {
    }

    /** Reserva escalado na rodada, para a consolidação. */
    record ReservaConsolidacao(Long escalacaoId, Long timeId, Long atletaId, String posicao, BigDecimal pontos,
            boolean jogou, boolean luxo) {
    }

    /** Reservas de todas as escalações da rodada, na ordem das posições. */
    List<ReservaConsolidacao> reservasConsolidacao(Long rodadaId) {
        return jdbc.query("""
                SELECT e.id AS escalacao_id, e.time_id, er.atleta_id, p.codigo AS posicao, ar.pontos,
                       COALESCE(pa.jogou, FALSE) AS jogou, er.luxo
                FROM escalacao e
                JOIN escalacao_reserva er ON er.escalacao_id = e.id
                JOIN atleta a ON a.id = er.atleta_id
                JOIN posicao p ON p.id = a.posicao_id
                LEFT JOIN atleta_rodada ar ON ar.atleta_id = er.atleta_id AND ar.rodada_id = :rodada
                LEFT JOIN pontuacao_atleta_rodada pa ON pa.atleta_id = er.atleta_id AND pa.rodada_id = :rodada
                WHERE e.rodada_id = :rodada
                ORDER BY e.time_id, p.id, er.atleta_id
                """, new MapSqlParameterSource("rodada", rodadaId),
                (rs, n) -> new ReservaConsolidacao(rs.getLong("escalacao_id"), rs.getLong("time_id"),
                        rs.getLong("atleta_id"), rs.getString("posicao"), rs.getBigDecimal("pontos"),
                        rs.getBoolean("jogou"), rs.getBoolean("luxo")));
    }

    /** Grava quem cada reserva substituiu na rodada (regrava tudo: idempotente). */
    void gravarSubstituicoes(Long rodadaId, Map<Long, Map<Long, Long>> porEscalacao) {
        jdbc.update("""
                UPDATE escalacao_reserva er SET substituiu_id = NULL
                FROM escalacao e WHERE e.id = er.escalacao_id AND e.rodada_id = :rodada AND er.substituiu_id IS NOT NULL
                """, new MapSqlParameterSource("rodada", rodadaId));
        porEscalacao.forEach((escalacao, trocas) -> trocas.forEach((reserva, titular) -> jdbc.update(
                "UPDATE escalacao_reserva SET substituiu_id = :titular WHERE escalacao_id = :escalacao AND atleta_id = :reserva",
                new MapSqlParameterSource("titular", titular).addValue("escalacao", escalacao)
                        .addValue("reserva", reserva))));
    }

    /**
     * Todos os atletas escalados na rodada, com os pontos feitos nela e o preço na rodada seguinte (nulos quando
     * não há linha em {@code atleta_rodada}).
     */
    List<LinhaConsolidacao> linhasConsolidacao(Long rodadaId, Long proximaRodadaId) {
        return jdbc.query("""
                SELECT e.time_id, e.capitao_id, ea.atleta_id, ea.preco_compra, ar.pontos, prox.preco AS preco_proxima,
                       p.codigo AS posicao, COALESCE(pa.jogou, FALSE) AS jogou
                FROM escalacao e
                JOIN escalacao_atleta ea ON ea.escalacao_id = e.id
                JOIN atleta a ON a.id = ea.atleta_id
                JOIN posicao p ON p.id = a.posicao_id
                LEFT JOIN pontuacao_atleta_rodada pa ON pa.atleta_id = ea.atleta_id AND pa.rodada_id = :rodada
                LEFT JOIN atleta_rodada ar ON ar.atleta_id = ea.atleta_id AND ar.rodada_id = :rodada
                LEFT JOIN atleta_rodada prox ON prox.atleta_id = ea.atleta_id AND prox.rodada_id = :proxima
                WHERE e.rodada_id = :rodada
                ORDER BY e.time_id, ea.atleta_id
                """, new MapSqlParameterSource("rodada", rodadaId).addValue("proxima", proximaRodadaId,
                Types.BIGINT),
                (rs, n) -> new LinhaConsolidacao(rs.getLong("time_id"), rs.getObject("capitao_id", Long.class),
                        rs.getLong("atleta_id"), rs.getBigDecimal("preco_compra"), rs.getBigDecimal("pontos"),
                        rs.getBigDecimal("preco_proxima"), rs.getString("posicao"), rs.getBoolean("jogou")));
    }

    /** Preço de compra das escalações da rodada = preço do mercado dela (sem preço, fica como está). */
    int atualizarPrecosDeCompra(Long rodadaId) {
        return jdbc.update("""
                UPDATE escalacao_atleta ea SET preco_compra = ar.preco
                FROM escalacao e, atleta_rodada ar
                WHERE e.id = ea.escalacao_id AND e.rodada_id = :rodada
                  AND ar.rodada_id = e.rodada_id AND ar.atleta_id = ea.atleta_id
                  AND ea.preco_compra <> ar.preco
                """, new MapSqlParameterSource("rodada", rodadaId));
    }

    /** Grava (ou regrava) o resultado do time na rodada. */
    void gravarResultado(Long timeId, Long rodadaId, BigDecimal pontos, BigDecimal patrimonio, BigDecimal valorTime) {
        jdbc.update("""
                INSERT INTO time_rodada (time_id, rodada_id, pontos, patrimonio, valor_time)
                VALUES (:time, :rodada, :pontos, :patrimonio, :valor)
                ON CONFLICT (time_id, rodada_id) DO UPDATE
                    SET pontos = EXCLUDED.pontos, patrimonio = EXCLUDED.patrimonio, valor_time = EXCLUDED.valor_time
                """, new MapSqlParameterSource("time", timeId).addValue("rodada", rodadaId).addValue("pontos", pontos)
                .addValue("patrimonio", patrimonio).addValue("valor", valorTime));
    }
}
