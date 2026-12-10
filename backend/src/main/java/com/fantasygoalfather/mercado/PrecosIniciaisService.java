package com.fantasygoalfather.mercado;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Esquema;
import com.fantasygoalfather.catalogo.EsquemaRepository;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.mercado.MercadoDtos.CustoEsquemaDto;
import com.fantasygoalfather.mercado.MercadoDtos.FaixaPrecoDto;
import com.fantasygoalfather.mercado.MercadoDtos.PrecosIniciaisDto;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Preços da rodada 1 (docs/REGRAS.md §5): quem está vinculado ao arquivo do Cartola 2026 entra com o preço
 * final, a média e os jogos de lá; os novos entram com o preço da faixa da posição
 * ({@code faixa_preco_inicial}), média 0 e 0 jogos. Vale para todos os atletas com clube.
 */
@Service
@Transactional
public class PrecosIniciaisService {

    private static final Logger log = LoggerFactory.getLogger(PrecosIniciaisService.class);

    private final CatalogoService catalogo;
    private final RodadaRepository rodadas;
    private final EsquemaRepository esquemas;
    private final ConfigJogoRepository configs;
    private final NamedParameterJdbcTemplate jdbc;

    public PrecosIniciaisService(CatalogoService catalogo, RodadaRepository rodadas, EsquemaRepository esquemas,
            ConfigJogoRepository configs, NamedParameterJdbcTemplate jdbc) {
        this.catalogo = catalogo;
        this.rodadas = rodadas;
        this.esquemas = esquemas;
        this.configs = configs;
        this.jdbc = jdbc;
    }

    /**
     * Define (ou redefine) os preços da rodada 1. Idempotente: rodar de novo recalcula as mesmas linhas, e
     * atletas vinculados ou com clube depois da primeira execução passam a ter preço. Só com o mercado da
     * rodada 1 aberto: depois disso os times já compraram por esses preços.
     */
    public PrecosIniciaisDto definir(Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        Rodada primeira = rodadas.findByTemporadaAndNumero(temporada, 1)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Rodada 1 de " + temporada.getAno()
                        + " não encontrada: sincronize a tabela da temporada antes"));
        if (primeira.getStatus() != StatusRodada.ABERTO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "O mercado da rodada 1 de "
                    + temporada.getAno() + " já fechou (" + primeira.getStatus() + "): os preços iniciais não mudam mais");
        }
        MapSqlParameterSource p = new MapSqlParameterSource("temporada", temporada.getId())
                .addValue("rodada", primeira.getId());

        List<String> semFaixa = jdbc.queryForList("""
                SELECT DISTINCT p.codigo FROM atleta a
                JOIN posicao p ON p.id = a.posicao_id
                LEFT JOIN atleta_cartola_2026 c ON c.atleta_id = a.id
                LEFT JOIN faixa_preco_inicial f ON f.temporada_id = :temporada AND f.posicao_id = a.posicao_id
                WHERE a.clube_id IS NOT NULL AND c.cartola_id IS NULL AND f.preco IS NULL
                ORDER BY p.codigo
                """, p, String.class);
        if (!semFaixa.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sem faixa de preço inicial em "
                    + temporada.getAno() + " para " + semFaixa + ": defina em /api/admin/mercado/faixas-preco-inicial");
        }

        int atletas = jdbc.update("""
                INSERT INTO atleta_rodada (atleta_id, rodada_id, preco, variacao, media, pontos, jogos)
                SELECT a.id, :rodada, COALESCE(c.preco, f.preco), 0, COALESCE(c.media, 0), NULL, COALESCE(c.jogos, 0)
                FROM atleta a
                LEFT JOIN atleta_cartola_2026 c ON c.atleta_id = a.id
                LEFT JOIN faixa_preco_inicial f ON f.temporada_id = :temporada AND f.posicao_id = a.posicao_id
                WHERE a.clube_id IS NOT NULL
                ON CONFLICT (rodada_id, atleta_id) DO UPDATE
                    SET preco = EXCLUDED.preco, variacao = EXCLUDED.variacao, media = EXCLUDED.media,
                        jogos = EXCLUDED.jogos
                """, p);
        Integer doCartola = jdbc.queryForObject("""
                SELECT COUNT(*) FROM atleta a JOIN atleta_cartola_2026 c ON c.atleta_id = a.id
                WHERE a.clube_id IS NOT NULL
                """, p, Integer.class);
        int cartola = doCartola == null ? 0 : doCartola;
        BigDecimal cartoletas = configs.findById(temporada.getId()).map(c -> c.getCartoletasIniciais()).orElse(null);
        List<CustoEsquemaDto> timeMediano = timeMediano(primeira.getId(), cartoletas);
        log.info("Preços iniciais de {}: {} atletas na rodada 1 ({} do Cartola 2026, {} pela faixa)",
                temporada.getAno(), atletas, cartola, atletas - cartola);
        return new PrecosIniciaisDto(temporada.getAno(), primeira.getNumero(), atletas, cartola, atletas - cartola,
                cartoletas, timeMediano);
    }

    /**
     * Custo, em cada esquema, de um time com o preço mediano de cada posição na rodada: confere se o preço
     * inicial permite montar um time de medianos com as cartoletas iniciais.
     */
    @Transactional(readOnly = true)
    public List<CustoEsquemaDto> timeMediano(Long rodadaId, BigDecimal cartoletas) {
        Map<String, BigDecimal> mediana = new HashMap<>();
        jdbc.query("""
                SELECT p.codigo, PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY ar.preco) AS mediana
                FROM atleta_rodada ar
                JOIN atleta a ON a.id = ar.atleta_id
                JOIN posicao p ON p.id = a.posicao_id
                WHERE ar.rodada_id = :rodada AND a.clube_id IS NOT NULL
                GROUP BY p.codigo
                """, new MapSqlParameterSource("rodada", rodadaId),
                rs -> {
                    mediana.put(rs.getString("codigo"), rs.getBigDecimal("mediana"));
                });
        List<CustoEsquemaDto> custos = new ArrayList<>();
        for (Esquema esquema : esquemas.findAll(Sort.by("id"))) {
            BigDecimal custo = BigDecimal.ZERO;
            for (Map.Entry<String, Integer> vaga : esquema.vagas().entrySet()) {
                BigDecimal preco = mediana.getOrDefault(vaga.getKey(), BigDecimal.ZERO);
                custo = custo.add(preco.multiply(BigDecimal.valueOf(vaga.getValue())));
            }
            custo = custo.setScale(2, RoundingMode.HALF_UP);
            custos.add(new CustoEsquemaDto(esquema.getCodigo(), custo,
                    cartoletas == null ? null : custo.compareTo(cartoletas) <= 0));
        }
        return custos;
    }

    @Transactional(readOnly = true)
    public List<FaixaPrecoDto> faixas(Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        return jdbc.query("""
                SELECT p.codigo, f.preco FROM faixa_preco_inicial f
                JOIN posicao p ON p.id = f.posicao_id
                WHERE f.temporada_id = :temporada
                ORDER BY p.id
                """, new MapSqlParameterSource("temporada", temporada.getId()),
                (rs, n) -> new FaixaPrecoDto(rs.getString("codigo"), rs.getBigDecimal("preco")));
    }

    /** Cria ou altera o preço inicial dos atletas novos de uma posição. Vale na próxima definição dos preços. */
    public FaixaPrecoDto definirFaixa(Integer ano, String posicao, BigDecimal preco) {
        Temporada temporada = catalogo.temporada(ano);
        String codigo = posicao.trim().toUpperCase(Locale.ROOT);
        int alteradas = jdbc.update("""
                INSERT INTO faixa_preco_inicial (temporada_id, posicao_id, preco)
                SELECT :temporada, p.id, :preco FROM posicao p WHERE p.codigo = :posicao
                ON CONFLICT (temporada_id, posicao_id) DO UPDATE SET preco = EXCLUDED.preco
                """, new MapSqlParameterSource("temporada", temporada.getId()).addValue("preco", preco)
                .addValue("posicao", codigo));
        if (alteradas == 0) {
            throw new RecursoNaoEncontradoException("Posição " + posicao + " não encontrada");
        }
        return new FaixaPrecoDto(codigo, preco.setScale(2, RoundingMode.HALF_UP));
    }
}
