package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.regras.ParametrosValorizacao;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valorização de preços (#23) pela {@link FormulaValorizacao}, com os parâmetros da temporada ({@code config_jogo}).
 * <p>
 * Quem jogou na rodada consolidada ({@code pontuacao_atleta_rodada.jogou}, técnicos inclusive) tem o preço
 * recalculado; quem não jogou repete o preço, com variação 0. Atleta sem preço na consolidada (novo no mercado) fica
 * com o preço de entrada. Todas as linhas da rodada seguinte são refeitas a partir da consolidada, então rodar de
 * novo depois de corrigir scouts (inclusive de quem deixou de ter jogado) dá o mesmo resultado de rodar uma vez só.
 */
@Component
class ValorizacaoPrecosCalculada implements ValorizacaoPrecos {

    private static final Logger log = LoggerFactory.getLogger(ValorizacaoPrecosCalculada.class);

    private final ConfigJogoRepository configs;
    private final NamedParameterJdbcTemplate jdbc;

    ValorizacaoPrecosCalculada(ConfigJogoRepository configs, NamedParameterJdbcTemplate jdbc) {
        this.configs = configs;
        this.jdbc = jdbc;
    }

    /** Atleta com preço nas duas rodadas e o que fez na consolidada. */
    private record Linha(long atletaId, BigDecimal preco, boolean jogou, BigDecimal pontos) {
    }

    @Override
    @Transactional
    public void valorizar(Rodada consolidada, Rodada proxima) {
        Long temporadaId = consolidada.getTemporada().getId();
        ParametrosValorizacao parametros = configs.findById(temporadaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Temporada da rodada " + consolidada.getNumero() + " sem configuração do jogo"))
                .getValorizacao();
        Map<Long, List<BigDecimal>> ultimosJogos = ultimosJogos(temporadaId, consolidada.getNumero(),
                parametros.janelaMedia());

        int altas = 0;
        int quedas = 0;
        List<MapSqlParameterSource> novos = new ArrayList<>();
        for (Linha linha : linhas(consolidada.getId(), proxima.getId())) {
            BigDecimal preco = linha.jogou()
                    ? FormulaValorizacao.novoPreco(parametros, consolidada.getNumero(), linha.preco(),
                            linha.pontos(), ultimosJogos.getOrDefault(linha.atletaId(), List.of()))
                    : linha.preco();
            BigDecimal variacao = preco.subtract(linha.preco());
            altas += variacao.signum() > 0 ? 1 : 0;
            quedas += variacao.signum() < 0 ? 1 : 0;
            novos.add(new MapSqlParameterSource("rodada", proxima.getId()).addValue("atleta", linha.atletaId())
                    .addValue("preco", preco).addValue("variacao", variacao));
        }
        jdbc.batchUpdate("""
                UPDATE atleta_rodada SET preco = :preco, variacao = :variacao
                WHERE rodada_id = :rodada AND atleta_id = :atleta
                """, novos.toArray(MapSqlParameterSource[]::new));
        log.info("Rodada {}: preços da rodada {} valorizados ({} altas, {} quedas, {} atletas)",
                consolidada.getNumero(), proxima.getNumero(), altas, quedas, novos.size());
    }

    private List<Linha> linhas(Long consolidadaId, Long proximaId) {
        return jdbc.query("""
                SELECT ar.atleta_id, ar.preco, COALESCE(p.jogou, FALSE) AS jogou, p.pontos
                FROM atleta_rodada ar
                JOIN atleta_rodada prox ON prox.atleta_id = ar.atleta_id AND prox.rodada_id = :proxima
                LEFT JOIN pontuacao_atleta_rodada p ON p.atleta_id = ar.atleta_id AND p.rodada_id = ar.rodada_id
                WHERE ar.rodada_id = :consolidada
                ORDER BY ar.atleta_id
                """, new MapSqlParameterSource("consolidada", consolidadaId).addValue("proxima", proximaId),
                (rs, n) -> new Linha(rs.getLong("atleta_id"), rs.getBigDecimal("preco"), rs.getBoolean("jogou"),
                        rs.getBigDecimal("pontos")));
    }

    /** Pontos de cada atleta nos últimos {@code janela} jogos da temporada antes da rodada {@code numero}. */
    private Map<Long, List<BigDecimal>> ultimosJogos(Long temporadaId, int numero, int janela) {
        Map<Long, List<BigDecimal>> jogos = new HashMap<>();
        jdbc.query("""
                SELECT atleta_id, pontos FROM (
                    SELECT p.atleta_id, p.pontos,
                           ROW_NUMBER() OVER (PARTITION BY p.atleta_id ORDER BY r.numero DESC) AS ordem
                    FROM pontuacao_atleta_rodada p
                    JOIN rodada r ON r.id = p.rodada_id
                    WHERE r.temporada_id = :temporada AND r.numero < :numero AND p.jogou
                ) anteriores
                WHERE ordem <= :janela
                """, new MapSqlParameterSource("temporada", temporadaId).addValue("numero", numero)
                .addValue("janela", janela), rs -> {
            jogos.computeIfAbsent(rs.getLong("atleta_id"), id -> new ArrayList<>()).add(rs.getBigDecimal("pontos"));
        });
        return jogos;
    }
}
