package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.ingestao.scouts.ScoutsNaPartida;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio;
import com.fantasygoalfather.pontuacao.CalculadoraPontuacao;
import com.fantasygoalfather.pontuacao.RegrasPontuacao;
import com.fantasygoalfather.pontuacao.ScoutsAtleta;
import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.regras.PartidaForaDaJanela;
import com.fantasygoalfather.regras.RegraScoutRepository;
import com.fantasygoalfather.rodada.CicloRepositorio.LinhaPontuacao;
import com.fantasygoalfather.rodada.CicloRepositorio.PartidaCiclo;
import com.fantasygoalfather.rodada.CicloRepositorio.RodadaInfo;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Cálculo dos pontos da rodada a partir dos scouts gravados, e as regras de janela e de prontidão das partidas.
 * Não grava nada nem chama a API: o {@link CicloRodadaService} orquestra.
 *
 * <h2>Janela da rodada</h2>
 * Começa no fechamento do mercado (o gravado na rodada ou o calculado) e termina no 1º jogo válido da rodada
 * seguinte (sem ela, {@code app.ciclo.janela-maxima} depois do fechamento). Fica fora da janela a partida adiada,
 * cancelada, antecipada para antes do fechamento ou remarcada para depois do fim. Com
 * {@code partida_fora_janela = INVALIDA} todos os atletas dela pontuam 0 (Cartola 2026); com {@code VALIDA}
 * ela conta, se tiver sido jogada e ingerida até a consolidação. Em nenhum dos casos ela trava a consolidação.
 */
@Service
class ApuracaoService {

    private final CicloRepositorio repositorio;
    private final ScoutsRepositorio scouts;
    private final TemporadaRepository temporadas;
    private final ConfigJogoRepository configs;
    private final RegraScoutRepository regrasScout;
    private final CicloProperties props;

    ApuracaoService(CicloRepositorio repositorio, ScoutsRepositorio scouts, TemporadaRepository temporadas,
            ConfigJogoRepository configs, RegraScoutRepository regrasScout, CicloProperties props) {
        this.repositorio = repositorio;
        this.scouts = scouts;
        this.temporadas = temporadas;
        this.configs = configs;
        this.regrasScout = regrasScout;
        this.props = props;
    }

    /** Intervalo em que uma partida vale para a rodada. {@code inicio} ou {@code fim} nulos: sem limite. */
    record Janela(Instant inicio, Instant fim) {

        boolean contem(PartidaCiclo p) {
            if (p.status() == StatusPartida.ADIADA || p.status() == StatusPartida.CANCELADA || p.dataHora() == null) {
                return false;
            }
            return (inicio == null || !p.dataHora().isBefore(inicio)) && (fim == null || p.dataHora().isBefore(fim));
        }
    }

    /** Situação de uma partida para a consolidação. */
    enum Prontidao {
        /** Encerrada, com os scouts gravados: pronta. */
        PRONTA,
        /** Fora da janela: não trava a consolidação. */
        FORA_DA_JANELA,
        /** Ainda não terminou (ou o status ainda não foi atualizado). */
        NAO_ENCERRADA,
        /** Encerrada, aguardando a busca (ou a confirmação) dos scouts. */
        AGUARDANDO_SCOUTS
    }

    /** Fechamento do mercado: o gravado na rodada ou {@code minutos_fechamento_mercado} antes do 1º jogo válido. */
    Optional<Instant> fechamento(RodadaInfo rodada) {
        if (rodada.fechamentoMercado() != null) {
            return Optional.of(rodada.fechamentoMercado());
        }
        Optional<Instant> primeiro = repositorio.primeiroJogoValido(rodada.id());
        Optional<Integer> minutos = repositorio.minutosFechamento(rodada.temporadaId());
        return primeiro.map(jogo -> jogo.minusSeconds(60L * minutos.orElse(0)));
    }

    Janela janela(RodadaInfo rodada) {
        Instant inicio = fechamento(rodada).orElse(null);
        Instant fim = repositorio.rodada(rodada.temporadaId(), rodada.numero() + 1)
                .flatMap(proxima -> repositorio.primeiroJogoValido(proxima.id()))
                .orElse(null);
        if (fim == null && inicio != null) {
            fim = inicio.plus(props.janelaMaxima());
        }
        return new Janela(inicio, fim);
    }

    Prontidao prontidao(PartidaCiclo p, Janela janela) {
        if (!janela.contem(p)) {
            return Prontidao.FORA_DA_JANELA;
        }
        if (p.status() != StatusPartida.ENCERRADA) {
            return Prontidao.NAO_ENCERRADA;
        }
        return scoutsProntos(p) ? Prontidao.PRONTA : Prontidao.AGUARDANDO_SCOUTS;
    }

    /**
     * Os scouts de uma partida encerrada estão prontos: convertidos, sem gol contra pendente e com atletas (ou a
     * busca já é definitiva e a API não tem estatísticas). Com {@code app.ciclo.aguardar-confirmacao}, só depois
     * da busca definitiva. Partida sem ID na API-Football: basta ter scouts lançados pelo ADMIN. Partida que o ADMIN
     * deu como pronta com dados manuais: sempre (API fora do ar).
     */
    boolean scoutsProntos(PartidaCiclo p) {
        if (p.scoutsManuais()) {
            return true;
        }
        if (!p.mapeada()) {
            return p.participacoes() > 0;
        }
        if (!p.convertida() || p.eventosPendentes()) {
            return false;
        }
        if (props.aguardarConfirmacao()) {
            return p.definitiva();
        }
        return p.participacoes() > 0 || p.definitiva();
    }

    /** Regras de pontuação da temporada (sem configuração própria, as da temporada atual). */
    RegrasPontuacao regras(long temporadaId) {
        Temporada temporada = temporadaComRegras(temporadaId);
        return RegrasPontuacao.de(regrasScout.findByTemporadaOrderByOrdemAsc(temporada), config(temporada.getId()));
    }

    ConfigJogo config(long temporadaId) {
        return configs.findById(temporadaId)
                .or(() -> temporadas.findByAtualTrue().flatMap(t -> configs.findById(t.getId())))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sem configuração do jogo para a temporada"));
    }

    private Temporada temporadaComRegras(long temporadaId) {
        Temporada propria = temporadas.findById(temporadaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Temporada " + temporadaId + " não encontrada"));
        if (configs.existsById(temporadaId) && !regrasScout.findByTemporadaOrderByOrdemAsc(propria).isEmpty()) {
            return propria;
        }
        return temporadas.findByAtualTrue().orElse(propria);
    }

    /**
     * Pontos de todos os atletas e técnicos da rodada, a partir dos scouts gravados de cada partida (API e
     * correções do ADMIN). Partida sem scouts não gera linha. Atleta com duas partidas na rodada (clube com jogo
     * remarcado para a mesma rodada): vale a primeira, como no mercado.
     * <ul>
     *   <li>Técnico: os técnicos (posição TEC) do clube no catálogo, com V se o clube venceu; ver
     *   {@link CalculadoraPontuacao#pontosTecnico}.</li>
     *   <li>{@code jogou} (média e jogos): entrou em campo numa partida que vale para a rodada; técnico: o clube
     *   jogou.</li>
     * </ul>
     */
    List<LinhaPontuacao> calcular(RodadaInfo rodada, List<PartidaCiclo> partidas, Janela janela) {
        CalculadoraPontuacao calculadora = new CalculadoraPontuacao(regras(rodada.temporadaId()));
        boolean foraValida = calculadora.regras().partidaForaDaJanela() == PartidaForaDaJanela.VALIDA;
        Map<Long, LinhaPontuacao> linhas = new LinkedHashMap<>();
        for (PartidaCiclo partida : partidas) {
            List<ScoutsNaPartida> daPartida = scouts.daPartida(partida.id());
            if (daPartida.isEmpty()) {
                continue;
            }
            boolean naJanela = janela.contem(partida);
            boolean conta = naJanela || foraValida;
            Map<Long, List<ScoutsNaPartida>> porClube = daPartida.stream()
                    .collect(Collectors.groupingBy(s -> Objects.requireNonNullElse(s.clubeId(), -1L),
                            LinkedHashMap::new, Collectors.toList()));
            Map<Long, List<Long>> tecnicos = repositorio.tecnicos(
                    List.of(partida.clubeCasaId(), partida.clubeVisitanteId()));
            for (Map.Entry<Long, List<ScoutsNaPartida>> clube : porClube.entrySet()) {
                Long clubeId = clube.getKey() == -1L ? null : clube.getKey();
                List<ScoutsAtleta> atletas = new ArrayList<>(clube.getValue().stream()
                        .map(ScoutsNaPartida::paraCalculo).toList());
                List<Long> tecnicosDoClube = clubeId == null ? List.of() : tecnicos.getOrDefault(clubeId, List.of());
                int vitoria = venceu(partida, clubeId) ? 1 : 0;
                for (Long tecnico : tecnicosDoClube) {
                    atletas.add(new ScoutsAtleta(tecnico, CalculadoraPontuacao.TECNICO, Map.of("V", vitoria), true));
                }
                Map<Long, BigDecimal> pontos = calculadora.pontuarClube(atletas, naJanela);
                for (ScoutsAtleta atleta : atletas) {
                    boolean jogou = conta && atleta.entrouEmCampo();
                    linhas.putIfAbsent(atleta.atletaId(), new LinhaPontuacao(atleta.atletaId(), partida.id(), clubeId,
                            pontos.get(atleta.atletaId()), jogou, !naJanela));
                }
            }
        }
        return List.copyOf(linhas.values());
    }

    private static boolean venceu(PartidaCiclo p, Long clubeId) {
        if (clubeId == null || p.status() != StatusPartida.ENCERRADA || p.placarCasa() == null
                || p.placarVisitante() == null) {
            return false;
        }
        if (clubeId == p.clubeCasaId()) {
            return p.placarCasa() > p.placarVisitante();
        }
        return clubeId == p.clubeVisitanteId() && p.placarVisitante() > p.placarCasa();
    }
}
