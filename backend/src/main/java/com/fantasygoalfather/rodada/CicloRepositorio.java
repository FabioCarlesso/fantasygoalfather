package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.StatusRodada;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acesso às tabelas do ciclo ({@code ciclo_rodada}, {@code pontuacao_atleta_rodada}) e às consultas dele. */
@Repository
class CicloRepositorio {

    /** Rodada com o que o ciclo precisa, sem entidade JPA (lida a cada passo, fora de transação longa). */
    record RodadaInfo(long id, long temporadaId, int ano, int numero, StatusRodada status, Instant fechamentoMercado) {
    }

    /**
     * Partida da rodada com o estado da ingestão dos scouts.
     *
     * @param mapeada tem ID na API-Football (sem ID, os scouts só vêm do ADMIN)
     * @param convertida os scouts da API já foram convertidos ao menos uma vez
     * @param participacoes atletas com participação gravada (API ou manual)
     * @param resultadoManual status e placar definidos pelo ADMIN (a sincronização não os altera)
     * @param scoutsManuais o ADMIN deu a partida como pronta só com dados manuais
     */
    record PartidaCiclo(long id, StatusPartida status, Instant dataHora, long clubeCasaId, long clubeVisitanteId,
            Integer placarCasa, Integer placarVisitante, boolean mapeada, boolean convertida,
            boolean eventosPendentes, boolean definitiva, int participacoes, boolean resultadoManual,
            boolean scoutsManuais, String casa, String visitante) {
    }

    /** Horários de cada passo do ciclo da rodada (nulos enquanto o passo não aconteceu). */
    record Marcos(Instant abertaEm, Instant fechadaEm, Instant apuracaoIniciadaEm, Instant ultimaApuracaoEm,
            Instant consolidadaEm) {

        static final Marcos VAZIO = new Marcos(null, null, null, null, null);
    }

    /** Pontos de um atleta na rodada, prontos para gravar em {@code pontuacao_atleta_rodada}. */
    record LinhaPontuacao(long atletaId, long partidaId, Long clubeId, BigDecimal pontos, boolean jogou,
            boolean foraDaJanela) {
    }

    /** Coluna de {@code ciclo_rodada} de cada marco. */
    enum Marco {
        ABERTA("aberta_em"),
        FECHADA("fechada_em"),
        APURACAO_INICIADA("apuracao_iniciada_em"),
        ULTIMA_APURACAO("ultima_apuracao_em"),
        CONSOLIDADA("consolidada_em");

        private final String coluna;

        Marco(String coluna) {
            this.coluna = coluna;
        }
    }

    private static final String RODADA = """
            SELECT r.id, r.temporada_id, t.ano, r.numero, r.status, r.fechamento_mercado
            FROM rodada r JOIN temporada t ON t.id = r.temporada_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    CicloRepositorio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<RodadaInfo> rodada(long id) {
        return jdbc.query(RODADA + " WHERE r.id = :id", new MapSqlParameterSource("id", id), CicloRepositorio::rodada)
                .stream().findFirst();
    }

    Optional<RodadaInfo> rodada(long temporadaId, int numero) {
        return jdbc.query(RODADA + " WHERE r.temporada_id = :t AND r.numero = :n",
                new MapSqlParameterSource("t", temporadaId).addValue("n", numero), CicloRepositorio::rodada)
                .stream().findFirst();
    }

    /** Rodada atual: a primeira não consolidada; no fim da temporada, a última. */
    Optional<RodadaInfo> rodadaAtual(long temporadaId) {
        MapSqlParameterSource p = new MapSqlParameterSource("t", temporadaId);
        Optional<RodadaInfo> aberta = jdbc.query(RODADA
                + " WHERE r.temporada_id = :t AND r.status <> 'CONSOLIDADA' ORDER BY r.numero LIMIT 1", p,
                CicloRepositorio::rodada).stream().findFirst();
        return aberta.or(() -> jdbc.query(RODADA + " WHERE r.temporada_id = :t ORDER BY r.numero DESC LIMIT 1", p,
                CicloRepositorio::rodada).stream().findFirst());
    }

    /**
     * Muda o status só se ele ainda é {@code de} (duas instâncias nunca fazem a mesma transição) e grava o
     * horário de fechamento do mercado.
     *
     * @return se mudou
     */
    boolean mudarStatus(long rodadaId, StatusRodada de, StatusRodada para, Instant fechamentoMercado,
            boolean alterarFechamento) {
        MapSqlParameterSource p = new MapSqlParameterSource("id", rodadaId)
                .addValue("de", de.name())
                .addValue("para", para.name())
                .addValue("fechamento", offset(fechamentoMercado), java.sql.Types.TIMESTAMP_WITH_TIMEZONE);
        String fechamento = alterarFechamento ? ", fechamento_mercado = :fechamento" : "";
        return jdbc.update("UPDATE rodada SET status = :para" + fechamento + " WHERE id = :id AND status = :de",
                p) == 1;
    }

    List<PartidaCiclo> partidas(long rodadaId) {
        return jdbc.query("""
                SELECT p.id, p.status, p.data_hora, p.clube_casa_id, p.clube_visitante_id, p.placar_casa,
                       p.placar_visitante, p.resultado_manual, p.scouts_manuais, cc.abreviacao AS casa,
                       cv.abreviacao AS visitante, (m.id IS NOT NULL) AS mapeada,
                       (i.convertida_em IS NOT NULL) AS convertida, COALESCE(i.eventos_pendentes, FALSE) AS pendentes,
                       COALESCE(i.definitiva, FALSE) AS definitiva,
                       (SELECT COUNT(*) FROM participacao_partida pp WHERE pp.partida_id = p.id) AS participacoes
                FROM partida p
                JOIN clube cc ON cc.id = p.clube_casa_id
                JOIN clube cv ON cv.id = p.clube_visitante_id
                LEFT JOIN mapeamento_externo m
                       ON m.entidade = 'PARTIDA' AND m.provedor = 'API_FOOTBALL' AND m.id_interno = p.id
                LEFT JOIN ingestao_partida i ON i.partida_id = p.id
                WHERE p.rodada_id = :rodada
                ORDER BY p.data_hora NULLS LAST, p.id
                """, new MapSqlParameterSource("rodada", rodadaId), (rs, i) -> new PartidaCiclo(rs.getLong("id"),
                StatusPartida.valueOf(rs.getString("status")), instante(rs, "data_hora"), rs.getLong("clube_casa_id"),
                rs.getLong("clube_visitante_id"), (Integer) rs.getObject("placar_casa"),
                (Integer) rs.getObject("placar_visitante"), rs.getBoolean("mapeada"), rs.getBoolean("convertida"),
                rs.getBoolean("pendentes"), rs.getBoolean("definitiva"), rs.getInt("participacoes"),
                rs.getBoolean("resultado_manual"), rs.getBoolean("scouts_manuais"), rs.getString("casa"),
                rs.getString("visitante")));
    }

    /** Início do 1º jogo válido (nem adiado, nem cancelado) da rodada. */
    Optional<Instant> primeiroJogoValido(long rodadaId) {
        OffsetDateTime primeiro = jdbc.queryForObject("""
                SELECT MIN(data_hora) FROM partida
                WHERE rodada_id = :rodada AND data_hora IS NOT NULL AND status NOT IN ('ADIADA', 'CANCELADA')
                """, new MapSqlParameterSource("rodada", rodadaId), OffsetDateTime.class);
        return Optional.ofNullable(primeiro).map(OffsetDateTime::toInstant);
    }

    Optional<Integer> minutosFechamento(long temporadaId) {
        return jdbc.queryForList("""
                SELECT COALESCE(
                    (SELECT minutos_fechamento_mercado FROM config_jogo WHERE temporada_id = :t),
                    (SELECT c.minutos_fechamento_mercado FROM config_jogo c JOIN temporada t ON t.id = c.temporada_id
                     WHERE t.atual))
                """, new MapSqlParameterSource("t", temporadaId), Integer.class).stream()
                .filter(java.util.Objects::nonNull).findFirst();
    }

    Marcos marcos(long rodadaId) {
        return jdbc.query("SELECT * FROM ciclo_rodada WHERE rodada_id = :id", new MapSqlParameterSource("id", rodadaId),
                (rs, i) -> new Marcos(instante(rs, "aberta_em"), instante(rs, "fechada_em"),
                        instante(rs, "apuracao_iniciada_em"), instante(rs, "ultima_apuracao_em"),
                        instante(rs, "consolidada_em"))).stream().findFirst().orElse(Marcos.VAZIO);
    }

    /** Grava o horário do marco (a primeira vez; {@link Marco#ULTIMA_APURACAO} sempre atualiza). */
    void marcar(long rodadaId, Marco marco, Instant quando) {
        String coluna = marco.coluna;
        String atualizar = marco == Marco.ULTIMA_APURACAO ? "EXCLUDED." + coluna
                : "COALESCE(ciclo_rodada." + coluna + ", EXCLUDED." + coluna + ")";
        jdbc.update("INSERT INTO ciclo_rodada (rodada_id, " + coluna + ") VALUES (:id, :quando) "
                + "ON CONFLICT (rodada_id) DO UPDATE SET " + coluna + " = " + atualizar,
                new MapSqlParameterSource("id", rodadaId).addValue("quando", offset(quando)));
    }

    /** Técnicos (posição TEC) por clube atual. */
    Map<Long, List<Long>> tecnicos(Collection<Long> clubes) {
        Map<Long, List<Long>> porClube = new HashMap<>();
        if (clubes.isEmpty()) {
            return porClube;
        }
        jdbc.query("""
                SELECT a.id, a.clube_id FROM atleta a JOIN posicao po ON po.id = a.posicao_id
                WHERE po.codigo = 'TEC' AND a.clube_id IN (:clubes) ORDER BY a.id
                """, new MapSqlParameterSource("clubes", clubes), rs -> {
                    porClube.computeIfAbsent(rs.getLong("clube_id"), k -> new java.util.ArrayList<>())
                            .add(rs.getLong("id"));
                });
        return porClube;
    }

    /** Substitui os pontos da rodada (recalculados inteiros a cada apuração: idempotente). */
    void substituirPontuacao(long rodadaId, Collection<LinhaPontuacao> linhas, boolean parcial, Instant agora) {
        MapSqlParameterSource rodada = new MapSqlParameterSource("rodada", rodadaId);
        jdbc.update("DELETE FROM pontuacao_atleta_rodada WHERE rodada_id = :rodada", rodada);
        if (linhas.isEmpty()) {
            return;
        }
        MapSqlParameterSource[] lote = linhas.stream().map(l -> new MapSqlParameterSource("rodada", rodadaId)
                .addValue("atleta", l.atletaId())
                .addValue("partida", l.partidaId())
                .addValue("clube", l.clubeId(), java.sql.Types.BIGINT)
                .addValue("pontos", l.pontos())
                .addValue("jogou", l.jogou())
                .addValue("fora", l.foraDaJanela())
                .addValue("parcial", parcial)
                .addValue("agora", offset(agora))).toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO pontuacao_atleta_rodada (rodada_id, atleta_id, partida_id, clube_id, pontos, jogou,
                                                     fora_da_janela, parcial, atualizado_em)
                VALUES (:rodada, :atleta, :partida, :clube, :pontos, :jogou, :fora, :parcial, :agora)
                """, lote);
    }

    int contarPontuacoes(long rodadaId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM pontuacao_atleta_rodada WHERE rodada_id = :rodada",
                new MapSqlParameterSource("rodada", rodadaId), Integer.class);
        return n == null ? 0 : n;
    }

    /** {@code atleta_rodada.pontos} da rodada = pontos consolidados (0 para quem não pontuou). */
    int gravarPontosNoMercado(long rodadaId) {
        return jdbc.update("""
                UPDATE atleta_rodada ar SET pontos = COALESCE(
                    (SELECT p.pontos FROM pontuacao_atleta_rodada p
                     WHERE p.rodada_id = ar.rodada_id AND p.atleta_id = ar.atleta_id), 0)
                WHERE ar.rodada_id = :rodada
                """, new MapSqlParameterSource("rodada", rodadaId));
    }

    /**
     * Cria (ou atualiza a média e os jogos de) as linhas de {@code atleta_rodada} da rodada {@code proxima}:
     * <ul>
     *   <li>quem tem linha na {@code consolidada}: mesmo preço, variação 0;</li>
     *   <li>atletas com clube sem linha na {@code consolidada} (novos no catálogo): preço da faixa da posição
     *   ({@code faixa_preco_inicial} da temporada), se houver;</li>
     *   <li>média e jogos: só da temporada, pelas rodadas até a {@code consolidada} em que o atleta jogou
     *   ({@code pontuacao_atleta_rodada.jogou}); média = soma dos pontos ÷ jogos, como no Cartola.</li>
     * </ul>
     * Preço e variação de linhas que já existem não mudam (são da valorização). Idempotente.
     *
     * @return linhas criadas ou atualizadas
     */
    int criarPrecos(RodadaInfo consolidada, RodadaInfo proxima) {
        MapSqlParameterSource p = new MapSqlParameterSource("consolidada", consolidada.id())
                .addValue("proxima", proxima.id())
                .addValue("temporada", consolidada.temporadaId())
                .addValue("numero", consolidada.numero());
        return jdbc.update("""
                WITH desempenho AS (
                    SELECT par.atleta_id, COUNT(*) AS jogos, SUM(par.pontos) AS soma
                    FROM pontuacao_atleta_rodada par
                    JOIN rodada r ON r.id = par.rodada_id
                    WHERE r.temporada_id = :temporada AND r.numero <= :numero AND par.jogou
                    GROUP BY par.atleta_id
                ),
                base AS (
                    SELECT ar.atleta_id, ar.preco FROM atleta_rodada ar WHERE ar.rodada_id = :consolidada
                    UNION ALL
                    SELECT a.id, f.preco FROM atleta a
                    JOIN faixa_preco_inicial f ON f.temporada_id = :temporada AND f.posicao_id = a.posicao_id
                    WHERE a.clube_id IS NOT NULL
                      AND NOT EXISTS (SELECT 1 FROM atleta_rodada ar
                                      WHERE ar.rodada_id = :consolidada AND ar.atleta_id = a.id)
                )
                INSERT INTO atleta_rodada (atleta_id, rodada_id, preco, variacao, media, jogos)
                SELECT b.atleta_id, :proxima, b.preco, 0,
                       COALESCE(ROUND(d.soma / NULLIF(d.jogos, 0), 2), 0), COALESCE(d.jogos, 0)
                FROM base b LEFT JOIN desempenho d ON d.atleta_id = b.atleta_id
                ON CONFLICT (rodada_id, atleta_id) DO UPDATE SET media = EXCLUDED.media, jogos = EXCLUDED.jogos
                """, p);
    }

    /**
     * Impede, até o fim da transação, que alguém salve uma escalação (o salvamento trava a linha do time antes de
     * ler os preços): quem esperar lê os preços já recalculados. Leituras não esperam.
     */
    void travarEscalacoes() {
        jdbc.update("LOCK TABLE \"time\" IN EXCLUSIVE MODE", new MapSqlParameterSource());
    }

    /**
     * Volta as linhas de {@code atleta_rodada} da rodada {@code proxima} ao preço da {@code consolidada}, com
     * variação 0: o ponto de partida que a {@link ValorizacaoPrecos} espera, sem resto de um cálculo anterior.
     */
    void desfazerValorizacao(long consolidadaId, long proximaId) {
        jdbc.update("""
                UPDATE atleta_rodada p SET preco = c.preco, variacao = 0
                FROM atleta_rodada c
                WHERE p.rodada_id = :proxima AND c.rodada_id = :consolidada AND c.atleta_id = p.atleta_id
                """, new MapSqlParameterSource("proxima", proximaId).addValue("consolidada", consolidadaId));
    }

    /**
     * Preço de compra das escalações já salvas (ou copiadas) na rodada = preço atual do mercado dela. Atleta sem
     * preço na rodada fica como está.
     *
     * @return linhas alteradas
     */
    int atualizarPrecosDeCompra(long rodadaId) {
        return jdbc.update("""
                UPDATE escalacao_atleta ea SET preco_compra = ar.preco
                FROM escalacao e, atleta_rodada ar
                WHERE e.id = ea.escalacao_id AND e.rodada_id = :rodada AND ar.rodada_id = :rodada
                  AND ar.atleta_id = ea.atleta_id AND ar.preco <> ea.preco_compra
                """, new MapSqlParameterSource("rodada", rodadaId));
    }

    /** Rodada da partida. */
    Optional<RodadaInfo> rodadaDaPartida(long partidaId) {
        return jdbc.query(RODADA + " WHERE r.id = (SELECT rodada_id FROM partida WHERE id = :id)",
                new MapSqlParameterSource("id", partidaId), CicloRepositorio::rodada).stream().findFirst();
    }

    /** Clube da partida, para a tela do ADMIN. */
    record ClubeInfo(long id, String nome, String abreviacao) {
    }

    Map<Long, ClubeInfo> clubes(Collection<Long> ids) {
        Map<Long, ClubeInfo> clubes = new HashMap<>();
        jdbc.query("SELECT id, nome, abreviacao FROM clube WHERE id IN (:ids)", new MapSqlParameterSource("ids", ids),
                rs -> {
                    clubes.put(rs.getLong("id"),
                            new ClubeInfo(rs.getLong("id"), rs.getString("nome"), rs.getString("abreviacao")));
                });
        return clubes;
    }

    /** Jogador que pode ter scouts na partida. */
    record JogadorInfo(long id, String apelido, String posicao, Long clubeId) {
    }

    /** Jogadores (sem os técnicos) que hoje estão num dos clubes, na ordem das posições. */
    List<JogadorInfo> jogadores(Collection<Long> clubes) {
        return jdbc.query("""
                SELECT a.id, a.apelido, po.codigo, a.clube_id FROM atleta a JOIN posicao po ON po.id = a.posicao_id
                WHERE a.clube_id IN (:clubes) AND po.codigo <> 'TEC'
                ORDER BY a.posicao_id, a.apelido, a.id
                """, new MapSqlParameterSource("clubes", clubes), (rs, i) -> new JogadorInfo(rs.getLong("id"),
                rs.getString("apelido"), rs.getString("codigo"), rs.getLong("clube_id")));
    }

    /** Status, placar e (se informada) data definidos pelo ADMIN: a sincronização deixa de alterar a partida. */
    void definirResultadoManual(long partidaId, StatusPartida status, Integer casa, Integer visitante,
            Instant dataHora) {
        jdbc.update("""
                UPDATE partida SET status = :status, placar_casa = :casa, placar_visitante = :visitante,
                    data_hora = COALESCE(:dataHora, data_hora), resultado_manual = TRUE
                WHERE id = :id
                """, new MapSqlParameterSource("id", partidaId)
                .addValue("status", status.name())
                .addValue("casa", casa, java.sql.Types.INTEGER)
                .addValue("visitante", visitante, java.sql.Types.INTEGER)
                .addValue("dataHora", offset(dataHora), java.sql.Types.TIMESTAMP_WITH_TIMEZONE));
    }

    /** Devolve status, placar e data à sincronização (os valores ficam até a próxima). */
    void devolverResultado(long partidaId) {
        jdbc.update("UPDATE partida SET resultado_manual = FALSE WHERE id = :id",
                new MapSqlParameterSource("id", partidaId));
    }

    void definirScoutsManuais(long partidaId, boolean manuais) {
        jdbc.update("UPDATE partida SET scouts_manuais = :manuais WHERE id = :id",
                new MapSqlParameterSource("id", partidaId).addValue("manuais", manuais));
    }

    /** IDs dos atletas suspensos (automático) para cumprir na rodada. */
    Set<Long> suspensosNaRodada(long rodadaId) {
        return Set.copyOf(jdbc.queryForList("SELECT atleta_id FROM suspensao_atleta WHERE rodada_id = :rodada",
                new MapSqlParameterSource("rodada", rodadaId), Long.class));
    }

    private static RodadaInfo rodada(ResultSet rs, int i) throws SQLException {
        return new RodadaInfo(rs.getLong("id"), rs.getLong("temporada_id"), rs.getInt("ano"), rs.getInt("numero"),
                StatusRodada.valueOf(rs.getString("status")), instante(rs, "fechamento_mercado"));
    }

    static Instant instante(ResultSet rs, String coluna) throws SQLException {
        OffsetDateTime valor = rs.getObject(coluna, OffsetDateTime.class);
        return valor == null ? null : valor.toInstant();
    }

    static OffsetDateTime offset(Instant instante) {
        return instante == null ? null : instante.atOffset(ZoneOffset.UTC);
    }
}
