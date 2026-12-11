package com.fantasygoalfather.mercado;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.OrigemStatus;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.ingestao.ApiFootballException;
import com.fantasygoalfather.ingestao.CotaEsgotadaException;
import com.fantasygoalfather.ingestao.LesoesApiFootball.Desfalque;
import com.fantasygoalfather.ingestao.LesoesApiFootball;
import com.fantasygoalfather.mercado.MercadoDtos.AtletaStatusDto;
import com.fantasygoalfather.mercado.MercadoDtos.StatusAtletaDto;
import com.fantasygoalfather.observabilidade.MonitorJobs;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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
 * {@code MANUAL}) prevalece sobre o automático até a abertura da próxima rodada
 * ({@link #devolverManuais(long)}) ou até ele devolver o atleta ao automático. Suspenso é calculado na consolidação
 * (#18), não aqui, e prevalece sobre contundido.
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
    private final Integer temporadaDoCiclo;

    public StatusAtletaService(AtletaRepository atletas, RodadaRepository rodadas, CatalogoService catalogo,
            MercadoService mercado, LesoesApiFootball lesoes, MonitorJobs monitor, NamedParameterJdbcTemplate jdbc,
            PlatformTransactionManager transacoes, @Value("${app.ciclo.temporada:}") Integer temporadaDoCiclo) {
        this.atletas = atletas;
        this.rodadas = rodadas;
        this.catalogo = catalogo;
        this.mercado = mercado;
        this.lesoes = lesoes;
        this.monitor = monitor;
        this.jdbc = jdbc;
        this.transacao = new TransactionTemplate(transacoes);
        this.temporadaDoCiclo = temporadaDoCiclo;
    }

    /**
     * Atletas para a tela de status do ADMIN, por apelido. Filtros nulos são ignorados; {@code busca} procura no
     * apelido e no nome.
     */
    public Page<AtletaStatusDto> listar(Long clubeId, String posicao, StatusAtleta status, OrigemStatus origem,
            String busca, Pageable pagina) {
        List<Specification<Atleta>> filtros = new ArrayList<>();
        if (clubeId != null) {
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("clube").get("id"), clubeId));
        }
        if (posicao != null && !posicao.isBlank()) {
            String codigo = posicao.trim().toUpperCase(Locale.ROOT);
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("posicao").get("codigo"), codigo));
        }
        if (status != null) {
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("status"), status));
        }
        if (origem != null) {
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("statusOrigem"), origem));
        }
        if (busca != null && !busca.isBlank()) {
            String trecho = "%" + busca.trim().toLowerCase(Locale.ROOT) + "%";
            filtros.add((raiz, consulta, cb) -> cb.or(cb.like(cb.lower(raiz.get("apelido")), trecho),
                    cb.like(cb.lower(raiz.get("nome")), trecho)));
        }
        Pageable ordenada = PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(), Sort.by("apelido", "id"));
        return transacao.execute(t -> atletas.findAll(Specification.allOf(filtros), ordenada)
                .map(a -> new AtletaStatusDto(a.getId(), a.getNome(), a.getApelido(), a.getPosicao().getCodigo(),
                        a.getClube() == null ? null : new ClubeDto(a.getClube().getId(), a.getClube().getNome(),
                                a.getClube().getAbreviacao(), a.getClube().getEscudoUrl()),
                        a.getStatus(), a.getStatusOrigem())));
    }

    /**
     * Define o status pelo ADMIN (origem {@code MANUAL}): o automático não o altera até a abertura da próxima
     * rodada.
     */
    public StatusAtletaDto definirManual(Long atletaId, StatusAtleta status) {
        Long rodadaId = rodadaAtual();
        return transacao.execute(t -> {
            Atleta atleta = atleta(atletaId);
            atleta.definirStatusManual(status, rodadaId);
            log.info("Status do atleta {} ({}) definido pelo ADMIN: {}", atleta.getId(), atleta.getApelido(), status);
            return dto(atleta);
        });
    }

    /**
     * Devolve o atleta ao automático: "suspenso" se cumpre suspensão na rodada atual, senão "provável". Se ele estiver na lista de desfalques, volta a
     * contundido na próxima {@link #atualizarContundidos(Rodada)} (servida do cache, sem gastar cota).
     */
    public StatusAtletaDto voltarAoAutomatico(Long atletaId) {
        Long rodadaId = rodadaAtual();
        return transacao.execute(t -> {
            Atleta atleta = atleta(atletaId);
            atleta.voltarAoStatusAutomatico(rodadaId != null && Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM suspensao_atleta WHERE atleta_id = :atleta AND rodada_id = :rodada)
                    """, new MapSqlParameterSource("atleta", atletaId).addValue("rodada", rodadaId),
                    Boolean.class)));
            log.info("Status do atleta {} ({}) devolvido ao automático", atleta.getId(), atleta.getApelido());
            return dto(atleta);
        });
    }

    /**
     * Na abertura da rodada, devolve ao automático os status manuais dados nas anteriores; os já dados nesta ficam.
     * Idempotente. Roda na transação de quem chama, que reaplica em seguida as suspensões e os contundidos.
     *
     * @return quantos atletas voltaram ao automático
     */
    public int devolverManuais(long rodadaAbertaId) {
        int devolvidos = jdbc.update("""
                UPDATE atleta SET status = 'PROVAVEL', status_origem = 'AUTOMATICO', status_manual_rodada_id = NULL
                WHERE status_origem = 'MANUAL' AND status_manual_rodada_id IS DISTINCT FROM :rodada
                """, new MapSqlParameterSource("rodada", rodadaAbertaId));
        if (devolvidos > 0) {
            log.info("{} status manuais da rodada anterior devolvidos ao automático", devolvidos);
        }
        return devolvidos;
    }

    /** Rodada atual do ciclo; nula se a temporada ainda não tem rodadas. */
    private Long rodadaAtual() {
        try {
            return mercado.rodadaAtual(catalogo.temporada(temporadaDoCiclo)).getId();
        } catch (RecursoNaoEncontradoException e) {
            return null;
        }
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
     * "provável" os contundidos automáticos que saíram da lista. Atletas com status manual ou suspensos na rodada
     * não mudam.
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
        MapSqlParameterSource p = new MapSqlParameterSource("ids", ids).addValue("rodada", rodada.id());
        if (!ids.isEmpty()) {
            Integer contagem = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM atleta WHERE id IN (:ids) AND status_origem = 'MANUAL'", p, Integer.class);
            manuais = contagem == null ? 0 : contagem;
            contundidos = jdbc.update("""
                    UPDATE atleta SET status = 'CONTUNDIDO'
                    WHERE id IN (:ids) AND status_origem = 'AUTOMATICO'
                      AND NOT EXISTS (SELECT 1 FROM suspensao_atleta s
                                      WHERE s.atleta_id = atleta.id AND s.rodada_id = :rodada)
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
