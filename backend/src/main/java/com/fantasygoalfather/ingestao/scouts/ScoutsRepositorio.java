package com.fantasygoalfather.ingestao.scouts;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Acesso às tabelas de scouts ({@code participacao_partida}, {@code scout_atleta_partida}) e ao estado das
 * buscas ({@code ingestao_partida}). A leitura pública para a pontuação é {@link #daPartida(long)}.
 */
@Repository
public class ScoutsRepositorio {

    static final String API = "API";
    static final String MANUAL = "MANUAL";

    /** Partida com o que a ingestão precisa: IDs da API-Football, placar e data. */
    record PartidaInfo(long id, long temporadaId, int ano, int rodada, String status, OffsetDateTime dataHora,
            Integer placarCasa, Integer placarVisitante, long clubeCasaId, long clubeVisitanteId, String idExterno,
            String idExternoCasa, String idExternoVisitante, boolean scoutsManuais) {
    }

    /** Estado das buscas de uma partida. {@code buscas} = vezes que {@code fixtures/players} foi buscado. */
    record EstadoBusca(int buscas, Instant ultimaBusca, boolean definitiva, Instant convertidaEm,
            boolean eventosPendentes) {

        static final EstadoBusca NOVA = new EstadoBusca(0, null, false, null, false);
    }

    /** Participação e scouts da API de um atleta, prontos para gravar. */
    record Linha(long atletaId, Long clubeId, Integer minutos, boolean entrouEmCampo, Map<String, Integer> scouts) {
    }

    /** Atleta do catálogo mapeado na API-Football. */
    record AtletaMapeado(long id, String posicao) {
    }

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    ScoutsRepositorio(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    /** Scouts gravados de todos os atletas da partida (API e manuais), por clube e apelido. */
    public List<ScoutsNaPartida> daPartida(long partidaId) {
        Map<Long, Map<String, Integer>> scouts = new HashMap<>();
        Map<Long, Set<String>> manuais = new HashMap<>();
        jdbc.query("SELECT atleta_id, codigo, quantidade, origem FROM scout_atleta_partida WHERE partida_id = ?",
                rs -> {
                    long atleta = rs.getLong("atleta_id");
                    scouts.computeIfAbsent(atleta, k -> new LinkedHashMap<>())
                            .put(rs.getString("codigo"), rs.getInt("quantidade"));
                    if (MANUAL.equals(rs.getString("origem"))) {
                        manuais.computeIfAbsent(atleta, k -> new HashSet<>()).add(rs.getString("codigo"));
                    }
                }, partidaId);
        return jdbc.query("""
                SELECT pp.atleta_id, a.apelido, pp.clube_id, po.codigo AS posicao, pp.entrou_em_campo, pp.minutos,
                       pp.origem
                FROM participacao_partida pp
                JOIN atleta a ON a.id = pp.atleta_id
                JOIN posicao po ON po.id = a.posicao_id
                WHERE pp.partida_id = ?
                ORDER BY pp.clube_id, a.apelido, pp.atleta_id
                """, (rs, i) -> {
                    long atleta = rs.getLong("atleta_id");
                    return new ScoutsNaPartida(atleta, rs.getString("apelido"), (Long) rs.getObject("clube_id"),
                            rs.getString("posicao"), rs.getBoolean("entrou_em_campo"),
                            (Integer) rs.getObject("minutos"), scouts.getOrDefault(atleta, Map.of()),
                            manuais.getOrDefault(atleta, Set.of()), MANUAL.equals(rs.getString("origem")));
                }, partidaId);
    }

    Optional<PartidaInfo> partida(long partidaId) {
        return jdbc.query("""
                SELECT p.id, t.id AS temporada_id, t.ano, r.numero, p.status, p.data_hora, p.placar_casa,
                       p.placar_visitante, p.clube_casa_id, p.clube_visitante_id, p.scouts_manuais,
                       mp.id_externo AS externo, mc.id_externo AS externo_casa, mv.id_externo AS externo_visitante
                FROM partida p
                JOIN rodada r ON r.id = p.rodada_id
                JOIN temporada t ON t.id = r.temporada_id
                LEFT JOIN mapeamento_externo mp
                       ON mp.entidade = 'PARTIDA' AND mp.provedor = 'API_FOOTBALL' AND mp.id_interno = p.id
                LEFT JOIN mapeamento_externo mc
                       ON mc.entidade = 'CLUBE' AND mc.provedor = 'API_FOOTBALL' AND mc.id_interno = p.clube_casa_id
                LEFT JOIN mapeamento_externo mv ON mv.entidade = 'CLUBE' AND mv.provedor = 'API_FOOTBALL'
                       AND mv.id_interno = p.clube_visitante_id
                WHERE p.id = ?
                """, (rs, i) -> new PartidaInfo(rs.getLong("id"), rs.getLong("temporada_id"), rs.getInt("ano"),
                rs.getInt("numero"), rs.getString("status"), dataHora(rs, "data_hora"),
                (Integer) rs.getObject("placar_casa"), (Integer) rs.getObject("placar_visitante"),
                rs.getLong("clube_casa_id"), rs.getLong("clube_visitante_id"), rs.getString("externo"),
                rs.getString("externo_casa"), rs.getString("externo_visitante"), rs.getBoolean("scouts_manuais")),
                partidaId).stream().findFirst();
    }

    /** Partidas de uma rodada, na ordem dos jogos. */
    List<Long> partidasDaRodada(int ano, int rodada) {
        return jdbc.queryForList("""
                SELECT p.id FROM partida p
                JOIN rodada r ON r.id = p.rodada_id
                JOIN temporada t ON t.id = r.temporada_id
                WHERE t.ano = ? AND r.numero = ?
                ORDER BY p.data_hora NULLS LAST, p.id
                """, Long.class, ano, rodada);
    }

    /**
     * Partidas encerradas da temporada que ainda precisam de busca ou conversão, da mais antiga para a mais
     * nova: nunca convertidas, com GC pendente, ou com a confirmação do dia seguinte em aberto.
     */
    List<Long> pendentesDeBackfill(int ano, Instant primeiraBuscaAte, Instant confirmacaoAte) {
        return jdbc.queryForList("""
                SELECT p.id FROM partida p
                JOIN rodada r ON r.id = p.rodada_id
                JOIN temporada t ON t.id = r.temporada_id
                JOIN mapeamento_externo m
                     ON m.entidade = 'PARTIDA' AND m.provedor = 'API_FOOTBALL' AND m.id_interno = p.id
                LEFT JOIN ingestao_partida i ON i.partida_id = p.id
                WHERE t.ano = ? AND p.status = 'ENCERRADA' AND NOT p.scouts_manuais AND p.data_hora IS NOT NULL AND p.data_hora <= ?
                  AND (i.partida_id IS NULL OR i.convertida_em IS NULL OR i.eventos_pendentes
                       OR (NOT i.definitiva AND p.data_hora <= ?))
                ORDER BY p.data_hora, p.id
                """, Long.class, ano, Timestamp.from(primeiraBuscaAte), Timestamp.from(confirmacaoAte));
    }

    EstadoBusca estado(long partidaId) {
        return jdbc.query("""
                SELECT buscas, ultima_busca, definitiva, convertida_em, eventos_pendentes
                FROM ingestao_partida WHERE partida_id = ?
                """, (rs, i) -> new EstadoBusca(rs.getInt("buscas"), instante(rs, "ultima_busca"),
                rs.getBoolean("definitiva"), instante(rs, "convertida_em"), rs.getBoolean("eventos_pendentes")),
                partidaId).stream().findFirst().orElse(EstadoBusca.NOVA);
    }

    /** Conta uma busca real de {@code fixtures/players}. Grava na hora (fora da transação da conversão). */
    void registrarBusca(long partidaId, Instant quando, boolean definitiva) {
        jdbc.update("""
                INSERT INTO ingestao_partida (partida_id, buscas, ultima_busca, definitiva) VALUES (?, 1, ?, ?)
                ON CONFLICT (partida_id) DO UPDATE SET buscas = ingestao_partida.buscas + 1,
                    ultima_busca = EXCLUDED.ultima_busca,
                    definitiva = ingestao_partida.definitiva OR EXCLUDED.definitiva
                """, partidaId, Timestamp.from(quando), definitiva);
    }

    void registrarConversao(long partidaId, Instant quando, boolean eventosPendentes) {
        jdbc.update("""
                INSERT INTO ingestao_partida (partida_id, convertida_em, eventos_pendentes) VALUES (?, ?, ?)
                ON CONFLICT (partida_id) DO UPDATE SET convertida_em = EXCLUDED.convertida_em,
                    eventos_pendentes = EXCLUDED.eventos_pendentes
                """, partidaId, Timestamp.from(quando), eventosPendentes);
    }

    /** Minutos mínimos para o SG: da temporada da partida, senão da temporada atual, senão 1. */
    int minutosMinimosSg(long temporadaId) {
        Integer valor = jdbc.queryForObject("""
                SELECT COALESCE(
                    (SELECT minutos_minimos_sg FROM config_jogo WHERE temporada_id = ?),
                    (SELECT c.minutos_minimos_sg FROM config_jogo c JOIN temporada t ON t.id = c.temporada_id
                     WHERE t.atual),
                    1)
                """, Integer.class, temporadaId);
        return valor == null ? 1 : valor;
    }

    /** Atletas do catálogo pelos IDs da API-Football, com a posição atual. */
    Map<String, AtletaMapeado> atletasMapeados(Collection<String> idsExternos) {
        Map<String, AtletaMapeado> mapa = new HashMap<>();
        if (idsExternos.isEmpty()) {
            return mapa;
        }
        named.query("""
                SELECT m.id_externo, a.id, po.codigo
                FROM mapeamento_externo m
                JOIN atleta a ON a.id = m.id_interno
                JOIN posicao po ON po.id = a.posicao_id
                WHERE m.entidade = 'ATLETA' AND m.provedor = 'API_FOOTBALL' AND m.id_externo IN (:ids)
                """, new MapSqlParameterSource("ids", idsExternos),
                rs -> {
                    mapa.put(rs.getString("id_externo"), new AtletaMapeado(rs.getLong("id"), rs.getString("codigo")));
                });
        return mapa;
    }

    /**
     * Substitui o que veio da API para a partida, sem tocar no que é MANUAL. Idempotente: reprocessar a
     * mesma partida chega ao mesmo estado, sem duplicar.
     * <ul>
     *   <li>Participação: insere ou atualiza as da API; a MANUAL fica como está.</li>
     *   <li>Scouts: apaga os da API e insere os novos; um código MANUAL do mesmo atleta prevalece.</li>
     *   <li>Atleta que saiu da lista da API perde a participação da API, a não ser que tenha correção manual.</li>
     * </ul>
     *
     * @return quantas linhas de scout da API foram gravadas
     */
    int substituirDaApi(long partidaId, List<Linha> linhas) {
        jdbc.update("DELETE FROM scout_atleta_partida WHERE partida_id = ? AND origem = 'API'", partidaId);
        List<Long> presentes = new ArrayList<>();
        int gravados = 0;
        for (Linha linha : linhas) {
            presentes.add(linha.atletaId());
            jdbc.update("""
                    INSERT INTO participacao_partida (atleta_id, partida_id, clube_id, minutos, entrou_em_campo, origem)
                    VALUES (?, ?, ?, ?, ?, 'API')
                    ON CONFLICT (atleta_id, partida_id) DO UPDATE SET clube_id = EXCLUDED.clube_id,
                        minutos = EXCLUDED.minutos, entrou_em_campo = EXCLUDED.entrou_em_campo, atualizado_em = now()
                    WHERE participacao_partida.origem = 'API'
                    """, linha.atletaId(), partidaId, linha.clubeId(), linha.minutos(), linha.entrouEmCampo());
            for (Map.Entry<String, Integer> scout : linha.scouts().entrySet()) {
                gravados += jdbc.update("""
                        INSERT INTO scout_atleta_partida (atleta_id, partida_id, codigo, quantidade, origem)
                        VALUES (?, ?, ?, ?, 'API')
                        ON CONFLICT (atleta_id, partida_id, codigo) DO NOTHING
                        """, linha.atletaId(), partidaId, scout.getKey(), scout.getValue());
            }
        }
        MapSqlParameterSource params = new MapSqlParameterSource("partida", partidaId)
                .addValue("presentes", presentes.isEmpty() ? List.of(-1L) : presentes);
        named.update("""
                DELETE FROM participacao_partida pp
                WHERE pp.partida_id = :partida AND pp.origem = 'API' AND pp.atleta_id NOT IN (:presentes)
                  AND NOT EXISTS (SELECT 1 FROM scout_atleta_partida s
                                  WHERE s.atleta_id = pp.atleta_id AND s.partida_id = pp.partida_id)
                """, params);
        return gravados;
    }

    /**
     * Correção do ADMIN (origem MANUAL). Participação: cria se não existe (clube atual do atleta); minutos e
     * entrou em campo informados passam a ser MANUAL. Scouts informados passam a ser MANUAL (0 zera o valor
     * da API).
     */
    void gravarManual(long partidaId, long atletaId, Map<String, Integer> scouts, Boolean entrouEmCampo,
            Integer minutos) {
        boolean participacaoManual = entrouEmCampo != null || minutos != null;
        jdbc.update("""
                INSERT INTO participacao_partida (atleta_id, partida_id, clube_id, minutos, entrou_em_campo, origem)
                SELECT a.id, ?, a.clube_id, ?, ?, 'MANUAL' FROM atleta a WHERE a.id = ?
                ON CONFLICT (atleta_id, partida_id) DO NOTHING
                """, partidaId, minutos, entrouEmCampo == null || entrouEmCampo, atletaId);
        if (participacaoManual) {
            jdbc.update("""
                    UPDATE participacao_partida SET origem = 'MANUAL', atualizado_em = now(),
                        minutos = COALESCE(?, minutos), entrou_em_campo = COALESCE(?, entrou_em_campo)
                    WHERE atleta_id = ? AND partida_id = ?
                    """, minutos, entrouEmCampo, atletaId, partidaId);
        }
        for (Map.Entry<String, Integer> scout : scouts.entrySet()) {
            jdbc.update("""
                    INSERT INTO scout_atleta_partida (atleta_id, partida_id, codigo, quantidade, origem)
                    VALUES (?, ?, ?, ?, 'MANUAL')
                    ON CONFLICT (atleta_id, partida_id, codigo) DO UPDATE SET quantidade = EXCLUDED.quantidade,
                        origem = 'MANUAL', atualizado_em = now()
                    """, atletaId, partidaId, scout.getKey(), scout.getValue());
        }
    }

    /** Códigos de scout existentes nas regras (qualquer temporada). */
    Set<String> codigosValidos() {
        return new HashSet<>(jdbc.queryForList("SELECT DISTINCT codigo FROM regra_scout", String.class));
    }

    boolean atletaExiste(long atletaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM atleta WHERE id = ?)",
                Boolean.class, atletaId));
    }

    private static OffsetDateTime dataHora(ResultSet rs, String coluna) throws SQLException {
        Timestamp ts = rs.getTimestamp(coluna);
        return ts == null ? null : ts.toInstant().atOffset(ZoneOffset.UTC);
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        Timestamp ts = rs.getTimestamp(coluna);
        return ts == null ? null : ts.toInstant();
    }
}
