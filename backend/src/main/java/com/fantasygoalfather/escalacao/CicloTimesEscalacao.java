package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.escalacao.ConsultasEscalacao.LinhaConsolidacao;
import com.fantasygoalfather.escalacao.ConsultasEscalacao.ReservaConsolidacao;
import com.fantasygoalfather.mercado.MercadoService;
import com.fantasygoalfather.pontuacao.CalculadoraPontuacao;
import com.fantasygoalfather.pontuacao.PontuacaoService;
import com.fantasygoalfather.pontuacao.Substituicoes;
import com.fantasygoalfather.pontuacao.Substituicoes.Escalado;
import com.fantasygoalfather.rodada.CicloTimes;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Passos do ciclo da rodada (#18) que cabem aos times. Os dois métodos são idempotentes: rodar de novo regrava o
 * mesmo resultado.
 *
 * <ul>
 * <li>{@link #consolidar}: depois que os pontos finais dos atletas estão em {@code atleta_rodada.pontos}, grava em
 * {@code time_rodada} os pontos, o patrimônio e o valor de cada time.</li>
 * <li>{@link #abrirRodada}: na abertura do mercado, repete a última escalação de quem ainda não escalou.</li>
 * </ul>
 */
@Component
public class CicloTimesEscalacao implements CicloTimes {

    private static final Logger log = LoggerFactory.getLogger(CicloTimesEscalacao.class);

    private final TimeRepository times;
    private final EscalacaoRepository escalacoes;
    private final RodadaRepository rodadas;
    private final TimeService timeService;
    private final MercadoService mercado;
    private final PontuacaoService pontuacao;
    private final ConsultasEscalacao consultas;
    private final Clock relogio;

    public CicloTimesEscalacao(TimeRepository times, EscalacaoRepository escalacoes, RodadaRepository rodadas,
            TimeService timeService, MercadoService mercado, PontuacaoService pontuacao, ConsultasEscalacao consultas,
            Clock relogio) {
        this.times = times;
        this.escalacoes = escalacoes;
        this.rodadas = rodadas;
        this.timeService = timeService;
        this.mercado = mercado;
        this.pontuacao = pontuacao;
        this.consultas = consultas;
        this.relogio = relogio;
    }

    /**
     * Resultado de cada time na rodada, gravado em {@code time_rodada} (todos os times; quem não escalou fica com
     * 0 ponto e o patrimônio de antes):
     * <ul>
     * <li>{@code pontos}: Σ dos atletas escalados + bônus do capitão ({@link CalculadoraPontuacao#pontosTime}).
     * Atleta sem linha ou sem pontos em {@code atleta_rodada} vale 0. Antes, os reservas entram no lugar dos
     * titulares que não entraram em campo ({@link Substituicoes}); quem cada reserva substituiu fica gravado em
     * {@code escalacao_reserva.substituiu_id}.</li>
     * <li>{@code patrimonio}: patrimônio antes da rodada + Σ (preço na rodada seguinte − preço de compra). Atleta
     * sem preço na rodada seguinte (valorização ainda não feita) não varia.</li>
     * <li>{@code valor_time}: Σ dos preços da escalação depois da valorização.</li>
     * </ul>
     * Rode depois da valorização (#23) para o patrimônio já refletir os preços novos; rodar de novo atualiza.
     */
    @Override
    @Transactional
    public void consolidar(Rodada rodada) {
        Rodada atual = recarregar(rodada);
        Temporada temporada = atual.getTemporada();
        CalculadoraPontuacao calculadora = pontuacao.calculadora(temporada.getAno());
        Long proxima = rodadas.findByTemporadaAndNumero(temporada, atual.getNumero() + 1).map(Rodada::getId)
                .orElse(null);
        Map<Long, List<LinhaConsolidacao>> porTime = consultas.linhasConsolidacao(atual.getId(), proxima).stream()
                .collect(Collectors.groupingBy(LinhaConsolidacao::timeId));
        boolean reservasLigadas = timeService.config(temporada).isReservas();
        boolean luxoLigado = reservasLigadas && timeService.config(temporada).isReservaLuxo();
        Map<Long, List<ReservaConsolidacao>> reservasPorTime = reservasLigadas
                ? consultas.reservasConsolidacao(atual.getId()).stream()
                        .collect(Collectors.groupingBy(ReservaConsolidacao::timeId))
                : Map.of();
        Map<Long, Map<Long, Long>> substituicoes = new HashMap<>();

        List<Time> todos = times.findAll();
        for (Time time : todos) {
            BigDecimal antes = timeService.patrimonioAntes(time, atual);
            List<LinhaConsolidacao> linhas = porTime.getOrDefault(time.getId(), List.of());
            List<Escalado> titulares = new ArrayList<>();
            BigDecimal valorizacao = BigDecimal.ZERO;
            BigDecimal valorTime = BigDecimal.ZERO;
            Long capitao = null;
            for (LinhaConsolidacao linha : linhas) {
                BigDecimal pontosAtleta = linha.pontos() == null ? BigDecimal.ZERO : linha.pontos();
                titulares.add(new Escalado(linha.atletaId(), linha.posicao(), pontosAtleta, !linha.jogou(),
                        linha.jogou()));
                BigDecimal precoDepois = linha.precoProxima() == null ? linha.precoCompra() : linha.precoProxima();
                valorizacao = valorizacao.add(precoDepois.subtract(linha.precoCompra()));
                valorTime = valorTime.add(precoDepois);
                capitao = linha.capitaoId();
            }
            List<ReservaConsolidacao> reservas = reservasPorTime.getOrDefault(time.getId(), List.of());
            Substituicoes.Resultado efetivo = Substituicoes.aplicar(titulares, reservas.stream()
                    .map(r -> new Escalado(r.atletaId(), r.posicao(),
                            r.pontos() == null ? BigDecimal.ZERO : r.pontos(), false, r.jogou()))
                    .toList(), capitao, luxoLigado ? reservas.stream().filter(ReservaConsolidacao::luxo)
                            .map(ReservaConsolidacao::atletaId).findFirst().orElse(null) : null);
            if (!efetivo.trocas().isEmpty()) {
                Map<Long, Long> trocas = new LinkedHashMap<>();
                efetivo.trocas().forEach(t -> trocas.put(t.entrou(), t.saiu()));
                substituicoes.put(reservas.getFirst().escalacaoId(), trocas);
            }
            BigDecimal pontos = calculadora.pontosTime(efetivo.pontuam(), efetivo.capitao());
            BigDecimal patrimonio = antes.add(valorizacao).setScale(2, RoundingMode.HALF_UP);
            consultas.gravarResultado(time.getId(), atual.getId(), pontos, patrimonio,
                    valorTime.setScale(2, RoundingMode.HALF_UP));
        }
        consultas.gravarSubstituicoes(atual.getId(), substituicoes);
        log.info("Rodada {} de {} consolidada para {} times ({} escalados, {} com reserva em campo)",
                atual.getNumero(), temporada.getAno(), todos.size(), porTime.size(), substituicoes.size());
    }

    /**
     * Repete na rodada a última escalação (da mesma temporada) de cada time que ainda não escalou nela, marcada
     * como {@code copiada}. Os atletas são mantidos mesmo que agora estejam indisponíveis, sem clube ou sem preço
     * (pontuam 0, docs/REGRAS.md §1); o preço de compra passa a ser o do mercado da rodada e, sem preço, fica o
     * da escalação anterior. A cópia não passa pela validação: ao salvar, o usuário corrige o que estiver
     * inválido. Quem já tem escalação na rodada mantém os atletas e o capitão; só o preço de compra acompanha o do
     * mercado da rodada.
     */
    @Override
    @Transactional
    public void abrirRodada(Rodada rodada) {
        Rodada nova = recarregar(rodada);
        Temporada temporada = nova.getTemporada();
        // O ciclo (#18) consolida os times antes de criar os preços desta rodada (e antes da valorização, #23):
        // refaz a consolidação da rodada anterior agora, para o patrimônio refletir os preços novos. É idempotente.
        rodadas.findByTemporadaAndNumero(temporada, nova.getNumero() - 1)
                .filter(anterior -> anterior.getStatus() == StatusRodada.CONSOLIDADA)
                .ifPresent(this::consolidar);
        // Quem já escalou nesta rodada (antes de os preços dela existirem, ou antes de a valorização ser refeita)
        // passa a ter o preço atual do mercado, o mesmo que entrou no patrimônio; senão a diferença contaria duas vezes.
        int corrigidos = consultas.atualizarPrecosDeCompra(nova.getId());
        int copiadas = 0;
        for (Time time : times.findAll()) {
            if (escalacoes.findByTimeIdAndRodadaId(time.getId(), nova.getId()).isPresent()) {
                continue;
            }
            Optional<Escalacao> ultima = escalacoes.ultimaAntes(time.getId(), temporada.getId(), nova.getNumero());
            if (ultima.isEmpty()) {
                continue;
            }
            List<EscalacaoAtleta> anteriores = ultima.get().getAtletas();
            Map<Long, BigDecimal> precos = mercado.precos(nova,
                    anteriores.stream().map(EscalacaoAtleta::getAtletaId).toList());
            List<EscalacaoAtleta> atletas = anteriores.stream()
                    .map(a -> new EscalacaoAtleta(a.getAtletaId(),
                            precos.getOrDefault(a.getAtletaId(), a.getPrecoCompra())))
                    .toList();
            Escalacao copia = new Escalacao(time, nova);
            List<Long> reservas = ultima.get().getReservas().stream().map(EscalacaoReserva::getAtletaId).toList();
            copia.definir(ultima.get().getEsquema(), ultima.get().getCapitaoId(), atletas, reservas,
                    ultima.get().getReservaLuxoId(), true, OffsetDateTime.now(relogio));
            escalacoes.save(copia);
            copiadas++;
        }
        escalacoes.flush();
        log.info("Rodada {} de {} aberta: {} escalações repetidas da rodada anterior, {} preços de compra atualizados",
                nova.getNumero(), temporada.getAno(), copiadas, corrigidos);
    }

    private Rodada recarregar(Rodada rodada) {
        return rodadas.findById(rodada.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Rodada " + rodada.getId() + " não encontrada"));
    }
}
