package com.fantasygoalfather.mercado;

import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.OrigemStatus;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.mercado.MercadoDtos.AtletaMercadoDto;
import com.fantasygoalfather.mercado.MercadoDtos.ConfrontoDto;
import com.fantasygoalfather.mercado.MercadoDtos.StatusMercadoDto;
import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Consultas do mercado: a lista de atletas com preço da rodada (uma consulta com joins, filtros e ordenação
 * no banco) e o estado do mercado (rodada atual e fechamento).
 */
@Service
@Transactional(readOnly = true)
public class MercadoService {

    /** Campos aceitos em {@code ?sort=} e a expressão SQL de cada um. */
    private static final Map<String, String> ORDENACAO = Map.ofEntries(
            Map.entry("preco", "ar.preco"),
            Map.entry("variacao", "ar.variacao"),
            Map.entry("media", "ar.media"),
            Map.entry("jogos", "ar.jogos"),
            Map.entry("pontos", "ant.pontos"),
            Map.entry("ultimaPontuacao", "ant.pontos"),
            Map.entry("nome", "a.apelido"),
            Map.entry("apelido", "a.apelido"),
            Map.entry("clube", "c.abreviacao"),
            Map.entry("posicao", "a.posicao_id"),
            Map.entry("status", "a.status"));

    private final CatalogoService catalogo;
    private final RodadaRepository rodadas;
    private final ConfigJogoRepository configs;
    private final NamedParameterJdbcTemplate jdbc;
    private final Clock relogio;

    public MercadoService(CatalogoService catalogo, RodadaRepository rodadas, ConfigJogoRepository configs,
            NamedParameterJdbcTemplate jdbc, ObjectProvider<Clock> relogio) {
        this.catalogo = catalogo;
        this.rodadas = rodadas;
        this.configs = configs;
        this.jdbc = jdbc;
        this.relogio = relogio.getIfAvailable(Clock::systemUTC);
    }

    /** Rodada atual: a primeira ainda não consolidada ou, no fim da temporada, a última. */
    public Rodada rodadaAtual(Temporada temporada) {
        return rodadas.findFirstByTemporadaAndStatusNotOrderByNumeroAsc(temporada, StatusRodada.CONSOLIDADA)
                .or(() -> rodadas.findFirstByTemporadaOrderByNumeroDesc(temporada))
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Temporada " + temporada.getAno() + " ainda não tem rodadas"));
    }

    /** Rodada pelo número, ou a atual quando {@code numero} é nulo. */
    public Rodada rodada(Temporada temporada, Integer numero) {
        if (numero == null) {
            return rodadaAtual(temporada);
        }
        return rodadas.findByTemporadaAndNumero(temporada, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Rodada " + numero + " de " + temporada.getAno() + " não encontrada"));
    }

    /** Filtros do mercado; nulos são ignorados. */
    public record Filtros(String posicao, Long clube, StatusAtleta status, BigDecimal precoMin, BigDecimal precoMax) {
    }

    /**
     * Atletas com clube e preço no mercado da rodada (a atual, por padrão). Os preços são os da própria rodada
     * ou, se ela ainda não tem preços (valorização pendente), os da última rodada anterior que tem.
     */
    public Page<AtletaMercadoDto> listar(Integer ano, Integer numeroRodada, Filtros filtros, Pageable pageable) {
        Temporada temporada = catalogo.temporada(ano);
        Rodada rodada = rodada(temporada, numeroRodada);
        String ordem = ordem(pageable.getSort());
        Optional<Long> rodadaDosPrecos = rodadaDosPrecos(temporada, rodada.getNumero());
        if (rodadaDosPrecos.isEmpty()) {
            return Page.empty(pageable);
        }

        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("rodadaPrecos", rodadaDosPrecos.get())
                .addValue("anterior", rodadaAnterior(temporada, rodada.getNumero()), Types.BIGINT)
                .addValue("limite", pageable.getPageSize())
                .addValue("deslocamento", pageable.getOffset());
        StringBuilder where = new StringBuilder(" WHERE ar.rodada_id = :rodadaPrecos");
        if (filtros.posicao() != null && !filtros.posicao().isBlank()) {
            where.append(" AND p.codigo = :posicao");
            p.addValue("posicao", filtros.posicao().trim().toUpperCase(Locale.ROOT));
        }
        if (filtros.clube() != null) {
            where.append(" AND a.clube_id = :clube");
            p.addValue("clube", filtros.clube());
        }
        if (filtros.status() != null) {
            where.append(" AND a.status = :status");
            p.addValue("status", filtros.status().name());
        }
        if (filtros.precoMin() != null) {
            where.append(" AND ar.preco >= :precoMin");
            p.addValue("precoMin", filtros.precoMin());
        }
        if (filtros.precoMax() != null) {
            where.append(" AND ar.preco <= :precoMax");
            p.addValue("precoMax", filtros.precoMax());
        }

        String de = """
                 FROM atleta_rodada ar
                 JOIN atleta a ON a.id = ar.atleta_id
                 JOIN posicao p ON p.id = a.posicao_id
                 JOIN clube c ON c.id = a.clube_id
                 LEFT JOIN atleta_rodada ant ON ant.atleta_id = a.id AND ant.rodada_id = :anterior
                """ + where;
        String sql = """
                SELECT a.id, a.nome, a.apelido, a.foto_url, a.status, a.status_origem, p.codigo AS posicao,
                       c.id AS clube_id, c.nome AS clube_nome, c.abreviacao AS clube_abreviacao,
                       c.escudo_url AS clube_escudo, ar.preco, ar.variacao, ar.media, ar.jogos,
                       ant.pontos AS ultima_pontuacao, COUNT(*) OVER () AS total
                """ + de + " ORDER BY " + ordem + " LIMIT :limite OFFSET :deslocamento";

        List<Linha> linhas = jdbc.query(sql, p, MercadoService::linha);
        long total;
        if (!linhas.isEmpty()) {
            total = linhas.getFirst().total();
        } else if (pageable.getOffset() > 0) {
            // Página além do fim: o total vem de uma contagem à parte.
            Long contagem = jdbc.queryForObject("SELECT COUNT(*)" + de, p, Long.class);
            total = contagem == null ? 0 : contagem;
        } else {
            total = 0;
        }

        Map<Long, ConfrontoDto> confrontos = linhas.isEmpty() ? Map.of() : confrontos(rodada.getId());
        List<AtletaMercadoDto> conteudo = linhas.stream()
                .map(l -> l.dto(confrontos.get(l.clube().id())))
                .toList();
        return new PageImpl<>(conteudo, pageable, total);
    }

    /** Estado do mercado da rodada atual. */
    public StatusMercadoDto status(Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        Rodada rodada = rodadaAtual(temporada);
        OffsetDateTime agora = OffsetDateTime.now(relogio).withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime fechamento = rodada.getFechamentoMercado() == null ? null
                : rodada.getFechamentoMercado().withOffsetSameInstant(ZoneOffset.UTC);
        boolean calculado = false;
        if (fechamento == null) {
            fechamento = fechamentoCalculado(temporada, rodada).orElse(null);
            calculado = fechamento != null;
        }
        boolean aberto = rodada.getStatus() == StatusRodada.ABERTO
                && (fechamento == null || agora.isBefore(fechamento));
        return new StatusMercadoDto(temporada.getAno(), rodada.getNumero(), rodada.getStatus(), aberto, fechamento,
                calculado, agora);
    }

    /**
     * Se o mercado da rodada aceita alterações: status ABERTO e antes do fechamento (o gravado na rodada ou, sem
     * ele, o calculado pela regra). Mesmo critério do {@code aberto} de {@link #status(Integer)}.
     */
    public boolean mercadoAberto(Rodada rodada) {
        if (rodada.getStatus() != StatusRodada.ABERTO) {
            return false;
        }
        Temporada temporada = rodada.getTemporada();
        OffsetDateTime fechamento = rodada.getFechamentoMercado() != null ? rodada.getFechamentoMercado()
                : fechamentoCalculado(temporada, rodada).orElse(null);
        return fechamento == null || OffsetDateTime.now(relogio).isBefore(fechamento);
    }

    /**
     * Preço de compra de cada atleta no mercado da rodada: os da própria rodada ou, se ela ainda não tem preços,
     * os da última rodada anterior que tem (o mesmo critério de {@link #listar}). Atletas sem preço ficam de fora.
     */
    public Map<Long, BigDecimal> precos(Rodada rodada, Collection<Long> atletaIds) {
        Map<Long, BigDecimal> precos = new HashMap<>();
        if (atletaIds.isEmpty()) {
            return precos;
        }
        Optional<Long> rodadaDosPrecos = rodadaDosPrecos(rodada.getTemporada(), rodada.getNumero());
        if (rodadaDosPrecos.isEmpty()) {
            return precos;
        }
        jdbc.query("SELECT atleta_id, preco FROM atleta_rodada WHERE rodada_id = :rodada AND atleta_id IN (:atletas)",
                new MapSqlParameterSource("rodada", rodadaDosPrecos.get()).addValue("atletas", atletaIds),
                rs -> {
                    precos.put(rs.getLong("atleta_id"), rs.getBigDecimal("preco"));
                });
        return precos;
    }

    /**
     * Fechamento pela regra (docs/REGRAS.md §4): {@code minutos_fechamento_mercado} antes do 1º jogo válido
     * da rodada. Jogos adiados ou cancelados não contam.
     */
    private Optional<OffsetDateTime> fechamentoCalculado(Temporada temporada, Rodada rodada) {
        Optional<ConfigJogo> config = configs.findById(temporada.getId());
        if (config.isEmpty()) {
            return Optional.empty();
        }
        OffsetDateTime primeiroJogo = jdbc.queryForObject("""
                SELECT MIN(data_hora) FROM partida
                WHERE rodada_id = :rodada AND data_hora IS NOT NULL AND status NOT IN ('ADIADA', 'CANCELADA')
                """, new MapSqlParameterSource("rodada", rodada.getId()), OffsetDateTime.class);
        return Optional.ofNullable(primeiroJogo)
                .map(jogo -> jogo.minusMinutes(config.get().getMinutosFechamentoMercado())
                        .withOffsetSameInstant(ZoneOffset.UTC));
    }

    /** Última rodada até {@code numero} que já tem preços. */
    private Optional<Long> rodadaDosPrecos(Temporada temporada, int numero) {
        List<Long> ids = jdbc.queryForList("""
                SELECT r.id FROM rodada r
                WHERE r.temporada_id = :temporada AND r.numero <= :numero
                  AND EXISTS (SELECT 1 FROM atleta_rodada ar WHERE ar.rodada_id = r.id)
                ORDER BY r.numero DESC LIMIT 1
                """, new MapSqlParameterSource("temporada", temporada.getId()).addValue("numero", numero),
                Long.class);
        return ids.stream().findFirst();
    }

    /** ID da rodada anterior (para a última pontuação), ou nulo na rodada 1. */
    private Long rodadaAnterior(Temporada temporada, int numero) {
        return rodadas.findByTemporadaAndNumero(temporada, numero - 1).map(Rodada::getId).orElse(null);
    }

    /** Adversário de cada clube na rodada (uma consulta para a rodada inteira). */
    private Map<Long, ConfrontoDto> confrontos(Long rodadaId) {
        Map<Long, ConfrontoDto> porClube = new HashMap<>();
        jdbc.query("""
                SELECT p.data_hora,
                       cc.id AS casa_id, cc.nome AS casa_nome, cc.abreviacao AS casa_abreviacao,
                       cc.escudo_url AS casa_escudo,
                       cv.id AS visitante_id, cv.nome AS visitante_nome, cv.abreviacao AS visitante_abreviacao,
                       cv.escudo_url AS visitante_escudo
                FROM partida p
                JOIN clube cc ON cc.id = p.clube_casa_id
                JOIN clube cv ON cv.id = p.clube_visitante_id
                WHERE p.rodada_id = :rodada
                ORDER BY p.data_hora NULLS LAST, p.id
                """, new MapSqlParameterSource("rodada", rodadaId), rs -> {
            ClubeDto casa = new ClubeDto(rs.getLong("casa_id"), rs.getString("casa_nome"),
                    rs.getString("casa_abreviacao"), rs.getString("casa_escudo"));
            ClubeDto visitante = new ClubeDto(rs.getLong("visitante_id"), rs.getString("visitante_nome"),
                    rs.getString("visitante_abreviacao"), rs.getString("visitante_escudo"));
            OffsetDateTime dataHora = rs.getObject("data_hora", OffsetDateTime.class);
            // Clube com dois jogos na rodada (remarcação): vale o primeiro.
            porClube.putIfAbsent(casa.id(), new ConfrontoDto(visitante, true, dataHora));
            porClube.putIfAbsent(visitante.id(), new ConfrontoDto(casa, false, dataHora));
        });
        return porClube;
    }

    /** {@code ORDER BY} a partir de {@code ?sort=}, só com campos conhecidos; desempata por apelido e ID. */
    static String ordem(Sort sort) {
        List<String> partes = new ArrayList<>();
        for (Sort.Order ordem : sort) {
            String coluna = ORDENACAO.get(ordem.getProperty());
            if (coluna == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Campo de ordenação inválido: " + ordem.getProperty() + ". Use um de "
                                + ORDENACAO.keySet().stream().sorted().toList());
            }
            partes.add(coluna + (ordem.isAscending() ? " ASC NULLS LAST" : " DESC NULLS LAST"));
        }
        partes.add("a.apelido ASC");
        partes.add("a.id ASC");
        return String.join(", ", partes);
    }

    private record Linha(Long id, String nome, String apelido, String fotoUrl, StatusAtleta status,
            OrigemStatus statusOrigem, String posicao, ClubeDto clube, BigDecimal preco, BigDecimal variacao,
            BigDecimal media, Integer jogos, BigDecimal ultimaPontuacao, long total) {

        AtletaMercadoDto dto(ConfrontoDto confronto) {
            return new AtletaMercadoDto(id, nome, apelido, fotoUrl, posicao, clube, status, statusOrigem, preco,
                    variacao, media, jogos, ultimaPontuacao, confronto);
        }
    }

    private static Linha linha(ResultSet rs, int n) throws SQLException {
        return new Linha(rs.getLong("id"), rs.getString("nome"), rs.getString("apelido"), rs.getString("foto_url"),
                StatusAtleta.valueOf(rs.getString("status")), OrigemStatus.valueOf(rs.getString("status_origem")),
                rs.getString("posicao"),
                new ClubeDto(rs.getLong("clube_id"), rs.getString("clube_nome"), rs.getString("clube_abreviacao"),
                        rs.getString("clube_escudo")),
                rs.getBigDecimal("preco"), rs.getBigDecimal("variacao"), rs.getBigDecimal("media"),
                rs.getInt("jogos"), rs.getBigDecimal("ultima_pontuacao"), rs.getLong("total"));
    }
}
