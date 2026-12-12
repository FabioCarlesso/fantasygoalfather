package com.fantasygoalfather.liga;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.liga.CalculadoraPeriodos.Periodo;
import com.fantasygoalfather.liga.CalculadoraRanking.Linha;
import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.CalculadoraRanking.Resultado;
import com.fantasygoalfather.liga.LigaDtos.DestaquesDto;
import com.fantasygoalfather.liga.LigaDtos.LinhaRankingDto;
import com.fantasygoalfather.liga.LigaDtos.MitoDto;
import com.fantasygoalfather.liga.LigaDtos.PeriodoDto;
import com.fantasygoalfather.liga.LigaDtos.PodioDto;
import com.fantasygoalfather.liga.LigaDtos.RankingDto;
import com.fantasygoalfather.mercado.MercadoService;
import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classificação e destaques da liga, calculados a cada consulta a partir de {@code time_rodada}. Nada é gravado:
 * uma correção reprocessada pelo ADMIN aparece na consulta seguinte. Só contam as rodadas CONSOLIDADAS.
 */
@Service
@Transactional(readOnly = true)
public class RankingService {

    private static final int MAIS_ESCALADOS = 5;
    private static final int PODIO = 3;

    private final LigaService ligas;
    private final ConsultasLiga consultas;
    private final CatalogoService catalogo;
    private final RodadaRepository rodadas;
    private final ConfigJogoRepository configs;
    private final MercadoService mercado;

    RankingService(LigaService ligas, ConsultasLiga consultas, CatalogoService catalogo, RodadaRepository rodadas,
            ConfigJogoRepository configs, MercadoService mercado) {
        this.ligas = ligas;
        this.consultas = consultas;
        this.catalogo = catalogo;
        this.rodadas = rodadas;
        this.configs = configs;
        this.mercado = mercado;
    }

    /**
     * Ranking depois da rodada (a última consolidada, por padrão).
     *
     * @throws RecursoNaoEncontradoException liga que o usuário não vê ou rodada ainda não consolidada
     */
    public RankingDto ranking(Long ligaId, UsuarioLogado eu, Integer ano, Integer rodada) {
        return ranking(ligaId, eu, ano, rodada, null);
    }

    /**
     * Ranking depois da rodada, na temporada ou num período (#28). No período, o "geral" soma só as rodadas dele e a
     * rodada padrão é a última consolidada dele (sem nenhuma, todos com 0).
     *
     * @param codigoPeriodo {@code TURNO-1}, {@code MES-2026-05}...; nulo, a temporada toda
     * @throws RecursoNaoEncontradoException liga que o usuário não vê, período que ela não tem, ou rodada fora dele
     *     ou ainda não consolidada
     */
    public RankingDto ranking(Long ligaId, UsuarioLogado eu, Integer ano, Integer rodada, String codigoPeriodo) {
        Liga liga = ligas.acessivel(ligaId, eu);
        Temporada temporada = catalogo.temporada(ano);
        List<Integer> todas = consultas.rodadasConsolidadas(temporada.getId());
        Periodo periodo = codigoPeriodo == null ? null
                : CalculadoraPeriodos.porCodigo(periodosDa(liga, temporada), codigoPeriodo)
                        .orElseThrow(() -> new RecursoNaoEncontradoException(
                                "A liga não tem o período " + codigoPeriodo + " em " + temporada.getAno()));
        List<Integer> consolidadas = periodo == null ? todas : periodo.encerradas(todas);
        Integer referencia = rodada != null ? rodada : consolidadas.isEmpty() ? null : consolidadas.getLast();
        if (referencia != null && !consolidadas.contains(referencia)) {
            throw new RecursoNaoEncontradoException(periodo != null && !periodo.rodadas().contains(referencia)
                    ? "A rodada " + referencia + " não faz parte do período " + periodo.nome()
                    : "A rodada " + referencia + " de " + temporada.getAno() + " ainda não foi consolidada");
        }
        List<Participante> participantes = participantes(liga, temporada);
        if (periodo != null) {
            participantes = CalculadoraPeriodos.recortar(participantes, periodo);
        }
        List<Linha> linhas = CalculadoraRanking.calcular(participantes, referencia,
                anterior(consolidadas, referencia), liga.getConfig().desempate());
        // O pódio é sempre o de agora (última rodada consolidada do período), mesmo com outra rodada pedida.
        List<Linha> atuais = consolidadas.isEmpty() || consolidadas.getLast().equals(referencia) ? linhas
                : CalculadoraRanking.calcular(participantes, consolidadas.getLast(), null,
                        liga.getConfig().desempate());
        return new RankingDto(ligas.dto(liga), temporada.getAno(), referencia, consolidadas,
                dtos(linhas, temporada, referencia, eu),
                periodo == null ? null : periodoDto(periodo, todas, atuais, eu));
    }

    /**
     * Turnos e, com a premiação mensal ligada, os meses da temporada, cada um com o pódio pelas rodadas
     * consolidadas. O mata-mata não tem períodos (lista vazia).
     */
    public List<PeriodoDto> periodos(Long ligaId, UsuarioLogado eu, Integer ano) {
        Liga liga = ligas.acessivel(ligaId, eu);
        Temporada temporada = catalogo.temporada(ano);
        List<Integer> todas = consultas.rodadasConsolidadas(temporada.getId());
        List<Participante> participantes = participantes(liga, temporada);
        return periodosDa(liga, temporada).stream().map(p -> {
            List<Integer> encerradas = p.encerradas(todas);
            List<Linha> linhas = encerradas.isEmpty() ? List.of()
                    : CalculadoraRanking.calcular(CalculadoraPeriodos.recortar(participantes, p),
                            encerradas.getLast(), null, liga.getConfig().desempate());
            return periodoDto(p, todas, linhas, eu);
        }).toList();
    }

    /**
     * Ranking com os pontos parciais de uma rodada em andamento somados ao das consolidadas (#25). A variação é em
     * relação à classificação atual, e o patrimônio é o de antes da rodada.
     *
     * @param parciais pontos parciais por time; quem não está no mapa tem 0
     */
    public List<LinhaRankingDto> comParciais(Long ligaId, UsuarioLogado eu, Temporada temporada, int rodada,
            Map<Long, BigDecimal> parciais) {
        Liga liga = ligas.acessivel(ligaId, eu);
        List<Integer> consolidadas = consultas.rodadasConsolidadas(temporada.getId());
        List<Participante> participantes = participantes(liga, temporada).stream().map(p -> {
            BigDecimal pontos = p.timeId() == null ? null : parciais.get(p.timeId());
            if (pontos == null) {
                return p;
            }
            NavigableMap<Integer, Resultado> resultados = new TreeMap<>(p.resultados());
            resultados.put(rodada, new Resultado(pontos, p.patrimonioEm(rodada)));
            return new Participante(p.usuarioId(), p.nome(), p.timeId(), p.time(), p.patrimonioInicial(), resultados);
        }).toList();
        List<Linha> linhas = CalculadoraRanking.calcular(participantes, rodada, anterior(consolidadas, rodada),
                liga.getConfig().desempate());
        return dtos(linhas, temporada, rodada, eu);
    }

    /** Destaques da rodada (a última consolidada, por padrão). Sem rodada consolidada, tudo vazio. */
    public DestaquesDto destaques(Long ligaId, UsuarioLogado eu, Integer ano, Integer numero) {
        Liga liga = ligas.acessivel(ligaId, eu);
        Temporada temporada = catalogo.temporada(ano);
        List<Integer> consolidadas = consultas.rodadasConsolidadas(temporada.getId());
        Integer escolhida = numero != null ? numero : consolidadas.isEmpty() ? null : consolidadas.getLast();
        if (escolhida == null) {
            return new DestaquesDto(temporada.getAno(), null, null, null, null, 0, List.of());
        }
        Rodada rodada = rodadas.findByTemporadaAndNumero(temporada, escolhida)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Rodada " + escolhida + " de " + temporada.getAno() + " não encontrada"));
        if (mercado.mercadoAberto(rodada)) {
            return new DestaquesDto(temporada.getAno(), escolhida, rodada.getStatus(), null, null, 0, List.of());
        }
        boolean consolidada = rodada.getStatus() == StatusRodada.CONSOLIDADA;
        List<Participante> participantes = participantes(liga, temporada);
        Set<Long> escalados = consultas.timesEscalados(temporada.getId(), escolhida);
        MitoDto mito = !consolidada ? null
                : CalculadoraRanking.calcular(participantes, escolhida, null, liga.getConfig().desempate()).stream()
                        .filter(l -> escalou(l.participante(), escalados))
                        .min(Comparator.comparingInt(Linha::posicaoRodada))
                        .map(l -> new MitoDto(l.participante().usuarioId(), l.participante().nome(),
                                l.participante().timeId(), l.participante().time(), l.pontosRodada()))
                        .orElse(null);
        int times = (int) participantes.stream().filter(p -> escalou(p, escalados)).count();
        return new DestaquesDto(temporada.getAno(), escolhida, rodada.getStatus(), mito,
                consolidada ? consultas.maiorPontuador(rodada.getId()).orElse(null) : null, times,
                consultas.maisEscalados(ligaId, rodada.getId(), MAIS_ESCALADOS));
    }

    private List<Periodo> periodosDa(Liga liga, Temporada temporada) {
        if (liga.getTipo() != TipoLiga.PONTOS_CORRIDOS) {
            return List.of();
        }
        List<Periodo> periodos = new ArrayList<>(CalculadoraPeriodos.turnos());
        if (liga.getConfig().mensal()) {
            periodos.addAll(CalculadoraPeriodos.meses(consultas.primeiroJogoPorRodada(temporada.getId())));
        }
        return periodos;
    }

    /** O pódio sai das linhas do ranking do período (vazio se nenhuma rodada dele foi consolidada). */
    private static PeriodoDto periodoDto(Periodo periodo, List<Integer> consolidadas, List<Linha> linhas,
            UsuarioLogado eu) {
        StatusPeriodo status = periodo.status(consolidadas);
        List<PodioDto> podio = status == StatusPeriodo.FUTURO ? List.of()
                : linhas.stream().limit(PODIO).map(l -> {
                    Participante p = l.participante();
                    return new PodioDto(l.posicaoGeral(), p.usuarioId(), p.nome(), p.timeId(), p.time(),
                            l.pontosGeral(), eu.id().equals(p.usuarioId()));
                }).toList();
        return new PeriodoDto(periodo.tipo(), periodo.codigo(), periodo.nome(), periodo.rodadas(),
                periodo.encerradas(consolidadas).size(), status, podio);
    }

    private List<Participante> participantes(Liga liga, Temporada temporada) {
        BigDecimal iniciais = configs.findById(temporada.getId()).map(ConfigJogo::getCartoletasIniciais)
                .orElse(BigDecimal.ZERO);
        return consultas.participantes(liga.getId(), temporada.getId(), iniciais);
    }

    /** Rodada consolidada imediatamente antes da de referência, ou nulo. */
    private static Integer anterior(List<Integer> consolidadas, Integer referencia) {
        return referencia == null ? null
                : consolidadas.stream().filter(n -> n < referencia).max(Comparator.naturalOrder()).orElse(null);
    }

    private static boolean escalou(Participante participante, Set<Long> timesEscalados) {
        return participante.timeId() != null && timesEscalados.contains(participante.timeId());
    }

    private List<LinhaRankingDto> dtos(List<Linha> linhas, Temporada temporada, Integer rodada, UsuarioLogado eu) {
        Set<Long> escalados = rodada == null ? Set.of() : consultas.timesEscalados(temporada.getId(), rodada);
        return linhas.stream().map(l -> {
            Participante p = l.participante();
            return new LinhaRankingDto(p.usuarioId(), p.nome(), p.timeId(), p.time(), eu.id().equals(p.usuarioId()),
                    escalou(p, escalados), l.posicaoGeral(), l.variacaoGeral(),
                    l.pontosGeral(), l.posicaoRodada(), l.variacaoRodada(), l.pontosRodada(), l.maiorPontuacao(),
                    l.patrimonio());
        }).toList();
    }
}
