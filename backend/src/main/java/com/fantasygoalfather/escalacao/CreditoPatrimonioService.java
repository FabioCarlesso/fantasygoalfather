package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.escalacao.CreditoDtos.CreditoDto;
import com.fantasygoalfather.escalacao.CreditoDtos.CreditoRodadaDto;
import com.fantasygoalfather.escalacao.CreditoDtos.CreditosDto;
import com.fantasygoalfather.escalacao.CreditoDtos.CriarCreditoRequest;
import com.fantasygoalfather.escalacao.CreditoDtos.SituacaoCredito;
import com.fantasygoalfather.mercado.MercadoService;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Créditos de patrimônio (#64): o ADMIN dá o mesmo valor a todos os times da temporada. O valor entra no patrimônio
 * por {@link TimeService#patrimonioAntes}; aqui ficam só o registro, a listagem e o estorno.
 */
@Service
@Transactional(readOnly = true)
public class CreditoPatrimonioService {

    private static final String SELECT = """
            SELECT c.id, c.valor, c.motivo, c.rodada_numero, u.nome AS criado_por, c.criado_em, c.estornado_em,
                   (SELECT r.status FROM rodada r WHERE r.temporada_id = c.temporada_id
                    AND r.numero = c.rodada_numero) AS status_rodada
            FROM credito_patrimonio c LEFT JOIN usuario u ON u.id = c.criado_por
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final CatalogoService catalogo;
    private final MercadoService mercado;
    private final TimeRepository times;
    private final Clock relogio;

    public CreditoPatrimonioService(NamedParameterJdbcTemplate jdbc, CatalogoService catalogo,
            MercadoService mercado, TimeRepository times, Clock relogio) {
        this.jdbc = jdbc;
        this.catalogo = catalogo;
        this.mercado = mercado;
        this.times = times;
        this.relogio = relogio;
    }

    public CreditosDto listar(Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        List<CreditoDto> creditos = jdbc.query(SELECT + """
                WHERE c.temporada_id = :temporada ORDER BY c.criado_em DESC, c.id DESC
                """, new MapSqlParameterSource("temporada", temporada.getId()), CreditoPatrimonioService::credito);
        return new CreditosDto(temporada.getAno(), rodadaDoNovo(temporada), times.count(), creditos);
    }

    /** Dá o crédito a todos os times, a partir da rodada atual (mercado aberto) ou da seguinte (fechado). */
    @Transactional
    public CreditoDto criar(Integer ano, CriarCreditoRequest request, Long usuarioId) {
        Temporada temporada = catalogo.temporada(ano);
        Integer rodada = rodadaDoNovo(temporada);
        if (rodada == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A temporada " + temporada.getAno() + " já terminou: não há rodada para o crédito valer");
        }
        Long id = jdbc.queryForObject("""
                INSERT INTO credito_patrimonio (temporada_id, rodada_numero, valor, motivo, criado_por, criado_em)
                VALUES (:temporada, :rodada, :valor, :motivo, :usuario, :agora) RETURNING id
                """, new MapSqlParameterSource("temporada", temporada.getId()).addValue("rodada", rodada)
                .addValue("valor", request.valor().setScale(2, RoundingMode.HALF_UP))
                .addValue("motivo", request.motivo().strip()).addValue("usuario", usuarioId)
                .addValue("agora", OffsetDateTime.now(relogio)), Long.class);
        return buscar(id);
    }

    /**
     * Tira o crédito do patrimônio de todos; só antes de a rodada em que ele vale entrar em apuração. A consolidação
     * roda durante a apuração: um estorno nesse meio deixaria o crédito gravado para uns times e não para outros.
     */
    @Transactional
    public CreditoDto estornar(Long id) {
        // Trava a linha: dois estornos ao mesmo tempo não passam juntos pela verificação.
        jdbc.query("SELECT id FROM credito_patrimonio WHERE id = :id FOR UPDATE",
                new MapSqlParameterSource("id", id), rs -> null);
        CreditoDto credito = buscar(id);
        switch (credito.situacao()) {
            case ESTORNADO -> throw new ResponseStatusException(HttpStatus.CONFLICT, "O crédito já foi estornado");
            case CONSOLIDADO -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A rodada " + credito.rodada() + " já foi consolidada com este crédito: não dá mais para estornar");
            case VALE -> {
                if (!credito.estornavel()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "A rodada " + credito.rodada()
                            + " está em apuração e pode consolidar a qualquer momento: não dá mais para estornar");
                }
                jdbc.update("UPDATE credito_patrimonio SET estornado_em = :agora WHERE id = :id",
                        new MapSqlParameterSource("id", id).addValue("agora", OffsetDateTime.now(relogio)));
            }
        }
        return buscar(id);
    }

    /** Créditos que passam a valer na rodada, para o aviso na escalação. */
    List<CreditoRodadaDto> daRodada(Rodada rodada) {
        return jdbc.query("""
                SELECT valor, motivo FROM credito_patrimonio
                WHERE temporada_id = :temporada AND rodada_numero = :numero AND estornado_em IS NULL
                ORDER BY criado_em, id
                """, new MapSqlParameterSource("temporada", rodada.getTemporada().getId())
                .addValue("numero", rodada.getNumero()),
                (rs, i) -> new CreditoRodadaDto(rs.getBigDecimal("valor"), rs.getString("motivo")));
    }

    private CreditoDto buscar(Long id) {
        return jdbc.query(SELECT + " WHERE c.id = :id", new MapSqlParameterSource("id", id),
                CreditoPatrimonioService::credito).stream().findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Crédito " + id + " não encontrado"));
    }

    /** Rodada em que um crédito dado agora passa a valer, ou nulo com a temporada encerrada. */
    private Integer rodadaDoNovo(Temporada temporada) {
        Rodada atual;
        try {
            atual = mercado.rodadaAtual(temporada);
        } catch (RecursoNaoEncontradoException semRodadas) {
            return 1;
        }
        if (atual.getStatus() == StatusRodada.CONSOLIDADA) {
            return null;
        }
        // Com o mercado fechado, a escalação da rodada atual já não muda: o crédito vale para a seguinte.
        return mercado.mercadoAberto(atual) ? atual.getNumero() : atual.getNumero() + 1;
    }

    private static CreditoDto credito(ResultSet rs, int linha) throws SQLException {
        OffsetDateTime estornado = rs.getObject("estornado_em", OffsetDateTime.class);
        String statusRodada = rs.getString("status_rodada");
        SituacaoCredito situacao = estornado != null ? SituacaoCredito.ESTORNADO
                : StatusRodada.CONSOLIDADA.name().equals(statusRodada) ? SituacaoCredito.CONSOLIDADO
                        : SituacaoCredito.VALE;
        boolean estornavel = situacao == SituacaoCredito.VALE
                && !StatusRodada.EM_APURACAO.name().equals(statusRodada);
        return new CreditoDto(rs.getLong("id"), rs.getBigDecimal("valor"), rs.getString("motivo"),
                rs.getInt("rodada_numero"), rs.getString("criado_por"),
                rs.getObject("criado_em", OffsetDateTime.class), estornado, situacao, estornavel);
    }
}
