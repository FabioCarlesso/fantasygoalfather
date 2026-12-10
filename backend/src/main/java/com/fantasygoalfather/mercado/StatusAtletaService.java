package com.fantasygoalfather.mercado;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.ingestao.ApiFootballException;
import com.fantasygoalfather.ingestao.CotaEsgotadaException;
import com.fantasygoalfather.ingestao.LesoesApiFootball;
import com.fantasygoalfather.ingestao.LesoesApiFootball.Desfalque;
import com.fantasygoalfather.mercado.MercadoDtos.StatusAtletaDto;
import com.fantasygoalfather.observabilidade.MonitorJobs;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Status dos atletas (docs/REGRAS.md §1). Contundido é automático, pelos desfalques da API-Football
 * ({@code /injuries}); provável e dúvida são manuais, com "provável" como padrão. A edição do ADMIN (origem
 * {@code MANUAL}) prevalece sobre o automático até ele devolver o atleta ao automático. Suspenso é calculado na
 * consolidação (#18), não aqui.
 */
@Service
public class StatusAtletaService {

    /** Nome do job no {@link MonitorJobs}. */
    public static final String JOB_CONTUNDIDOS = "contundidos-api-football";

    private static final Logger log = LoggerFactory.getLogger(StatusAtletaService.class);

    /** {@code ADIADA}: sem cota para a chamada; nada mudou e dá para tentar de novo depois. */
    public enum Situacao {
        CONCLUIDA,
        ADIADA
    }

    /**
     * Resultado da atualização dos contundidos.
     *
     * @param desfalques jogadores listados em {@code /injuries} para as partidas da rodada (sem as suspensões)
     * @param contundidos atletas automáticos marcados como contundidos
     * @param recuperados contundidos automáticos que não estão mais na lista e voltaram a "provável"
     * @param manuaisPreservados listados, mas com status manual do ADMIN (não mudaram)
     * @param semMapeamento listados sem atleta vinculado no catálogo
     */
    public record ResumoContundidos(Situacao situacao, Integer temporada, Integer rodada, int desfalques,
            int contundidos, int recuperados, int manuaisPreservados, int semMapeamento, String mensagem) {
    }

    private final AtletaRepository atletas;
    private final RodadaRepository rodadas;
    private final CatalogoService catalogo;
    private final MercadoService mercado;
    private final LesoesApiFootball lesoes;
    private final MonitorJobs monitor;
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transacao;

    public StatusAtletaService(AtletaRepository atletas, RodadaRepository rodadas, CatalogoService catalogo,
            MercadoService mercado, LesoesApiFootball lesoes, MonitorJobs monitor, NamedParameterJdbcTemplate jdbc,
            PlatformTransactionManager transacoes) {
        this.atletas = atletas;
        this.rodadas = rodadas;
        this.catalogo = catalogo;
        this.mercado = mercado;
        this.lesoes = lesoes;
        this.monitor = monitor;
        this.jdbc = jdbc;
        this.transacao = new TransactionTemplate(transacoes);
    }

    /** Define o status pelo ADMIN (origem {@code MANUAL}): o automático não o altera mais. */
    public StatusAtletaDto definirManual(Long atletaId, StatusAtleta status) {
        return transacao.execute(t -> {
            Atleta atleta = atleta(atletaId);
            atleta.definirStatusManual(status);
            log.info("Status do atleta {} ({}) definido pelo ADMIN: {}", atleta.getId(), atleta.getApelido(), status);
            return dto(atleta);
        });
    }

    /**
     * Devolve o atleta ao automático, com o padrão "provável". Se ele estiver na lista de desfalques, volta a
     * contundido na próxima {@link #atualizarContundidos(Rodada)} (servida do cache, sem gastar cota).
     */
    public StatusAtletaDto voltarAoAutomatico(Long atletaId) {
        return transacao.execute(t -> {
            Atleta atleta = atleta(atletaId);
            atleta.voltarAoStatusAutomatico();
            log.info("Status do atleta {} ({}) devolvido ao automático", atleta.getId(), atleta.getApelido());
            return dto(atleta);
        });
    }

    /** {@link #atualizarContundidos(Rodada)} para a rodada pelo número (padrão: a atual) da temporada. */
    public ResumoContundidos atualizarContundidos(Integer ano, Integer numeroRodada) {
        Rodada rodada = transacao.execute(t -> {
            Temporada temporada = catalogo.temporada(ano);
            return mercado.rodada(temporada, numeroRodada);
        });
        try {
            return atualizarContundidos(rodada);
        } catch (ApiFootballException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "API-Football: " + e.getMessage(), e);
        }
    }

    /**
     * Marca como contundidos os atletas listados em {@code /injuries} para as partidas da rodada, e devolve a
     * "provável" os contundidos automáticos que saíram da lista. Atletas com status manual não mudam.
     * Uma requisição por rodada (cache de 20 h), contada na cota; sem cota, adia sem mudar nada.
     * Roda no {@link MonitorJobs} como {@value #JOB_CONTUNDIDOS}: o ciclo da rodada (#18) chama este método
     * na abertura do mercado.
     *
     * @throws ApiFootballException se a API responde com erro
     */
    public ResumoContundidos atualizarContundidos(Rodada rodada) {
        Alvo alvo = transacao.execute(t -> {
            Rodada r = rodadas.findById(rodada.getId()).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Rodada " + rodada.getId() + " não encontrada"));
            return new Alvo(r.getId(), r.getNumero(), r.getTemporada().getAno());
        });
        return monitor.executarComResultado(JOB_CONTUNDIDOS, alvo.numero(), () -> {
            List<Desfalque> desfalques;
            try {
                // Fora da transação: a chamada pode esperar o intervalo mínimo da cota.
                desfalques = lesoes.desfalques(alvo.ano());
            } catch (CotaEsgotadaException e) {
                log.warn("Contundidos da rodada {} adiados: {}", alvo.numero(), e.getMessage());
                return new ResumoContundidos(Situacao.ADIADA, alvo.ano(), alvo.numero(), 0, 0, 0, 0, 0,
                        e.getMessage());
            }
            ResumoContundidos resumo = transacao.execute(t -> aplicar(alvo, desfalques));
            log.info("Contundidos da rodada {}: {}", alvo.numero(), resumo);
            return resumo;
        });
    }

    private record Alvo(Long id, Integer numero, Integer ano) {
    }

    private ResumoContundidos aplicar(Alvo rodada, List<Desfalque> desfalques) {
        Set<String> partidasDaRodada = new HashSet<>(jdbc.queryForList("""
                SELECT m.id_externo FROM mapeamento_externo m
                JOIN partida p ON p.id = m.id_interno
                WHERE m.entidade = 'PARTIDA' AND m.provedor = 'API_FOOTBALL' AND p.rodada_id = :rodada
                """, new MapSqlParameterSource("rodada", rodada.id()), String.class));
        Set<String> listados = new HashSet<>();
        for (Desfalque d : desfalques) {
            if (partidasDaRodada.contains(d.idPartida()) && !d.suspensao()) {
                listados.add(d.idAtleta());
            }
        }

        List<Long> ids = listados.isEmpty() ? List.of() : jdbc.queryForList("""
                SELECT id_interno FROM mapeamento_externo
                WHERE entidade = 'ATLETA' AND provedor = 'API_FOOTBALL' AND id_externo IN (:externos)
                """, new MapSqlParameterSource("externos", listados), Long.class);
        int semMapeamento = listados.size() - ids.size();

        int manuais = 0;
        int contundidos = 0;
        MapSqlParameterSource p = new MapSqlParameterSource("ids", ids);
        if (!ids.isEmpty()) {
            Integer contagem = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM atleta WHERE id IN (:ids) AND status_origem = 'MANUAL'", p, Integer.class);
            manuais = contagem == null ? 0 : contagem;
            contundidos = jdbc.update("""
                    UPDATE atleta SET status = 'CONTUNDIDO'
                    WHERE id IN (:ids) AND status_origem = 'AUTOMATICO'
                    """, p);
        }
        int recuperados = jdbc.update("""
                UPDATE atleta SET status = 'PROVAVEL'
                WHERE status = 'CONTUNDIDO' AND status_origem = 'AUTOMATICO'
                """ + (ids.isEmpty() ? "" : " AND id NOT IN (:ids)"), p);
        return new ResumoContundidos(Situacao.CONCLUIDA, rodada.ano(), rodada.numero(), listados.size(), contundidos,
                recuperados, manuais, semMapeamento, null);
    }

    private Atleta atleta(Long id) {
        return atletas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Atleta " + id + " não encontrado"));
    }

    private static StatusAtletaDto dto(Atleta atleta) {
        return new StatusAtletaDto(atleta.getId(), atleta.getApelido(), atleta.getStatus(), atleta.getStatusOrigem());
    }
}
