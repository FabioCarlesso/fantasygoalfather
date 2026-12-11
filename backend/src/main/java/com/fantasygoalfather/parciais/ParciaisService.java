package com.fantasygoalfather.parciais;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.escalacao.Time;
import com.fantasygoalfather.escalacao.TimeRepository;
import com.fantasygoalfather.liga.Liga;
import com.fantasygoalfather.liga.LigaDtos.LigaDto;
import com.fantasygoalfather.liga.LigaDtos.LinhaRankingDto;
import com.fantasygoalfather.liga.LigaService;
import com.fantasygoalfather.liga.RankingService;
import com.fantasygoalfather.mercado.MercadoService;
import com.fantasygoalfather.pontuacao.Substituicoes;
import com.fantasygoalfather.parciais.ApuracaoParcial.Retrato;
import com.fantasygoalfather.parciais.ConsultasParciais.Escalado;
import com.fantasygoalfather.parciais.ParciaisDtos.AtletaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.AtletasParciaisDto;
import com.fantasygoalfather.parciais.ParciaisDtos.LigaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ParciaisDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ParcialDoTimeDto;
import com.fantasygoalfather.parciais.ParciaisDtos.RodadaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.Situacao;
import com.fantasygoalfather.parciais.ParciaisDtos.SubstituicaoDto;
import com.fantasygoalfather.parciais.ParciaisDtos.TimeParcialDto;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Parciais da rodada, conforme o status dela:
 *
 * <ul>
 * <li>mercado aberto: a última rodada consolidada (ou nada, na 1ª). Nunca a rodada aberta, cujas escalações ainda
 * são secretas;</li>
 * <li>mercado fechado ou em apuração: os pontos apurados até agora, que mudam a cada ciclo;</li>
 * <li>temporada encerrada: a última rodada.</li>
 * </ul>
 *
 * Os pontos do time saem do mesmo {@code CalculadoraPontuacao.pontosTime} da consolidação.
 */
@Service
@Transactional(readOnly = true)
public class ParciaisService {

    /** Situações em que o resultado do atleta na rodada já está definido. */
    private static final Set<Situacao> TERMINOU = EnumSet.of(Situacao.JOGOU, Situacao.NAO_ENTROU);

    /** Titular que já não joga na rodada: o reserva pode entrar no lugar dele (#55). */
    private static final Set<Situacao> FORA = EnumSet.of(Situacao.NAO_ENTROU, Situacao.SEM_JOGO);

    private final CatalogoService catalogo;
    private final RodadaRepository rodadas;
    private final MercadoService mercado;
    private final TimeRepository times;
    private final LigaService ligas;
    private final RankingService rankings;
    private final ConsultasParciais consultas;
    private final ApuracaoParcial apuracao;

    ParciaisService(CatalogoService catalogo, RodadaRepository rodadas, MercadoService mercado, TimeRepository times,
            LigaService ligas, RankingService rankings, ConsultasParciais consultas, ApuracaoParcial apuracao) {
        this.catalogo = catalogo;
        this.rodadas = rodadas;
        this.mercado = mercado;
        this.times = times;
        this.ligas = ligas;
        this.rankings = rankings;
        this.consultas = consultas;
        this.apuracao = apuracao;
    }

    /**
     * Meu time e a liga.
     *
     * @param ligaId liga do ranking; nula: a primeira do usuário
     */
    public ParciaisDto parciais(UsuarioLogado eu, Long ligaId) {
        Temporada temporada = catalogo.temporada(null);
        Rodada rodada = rodada(temporada).orElse(null);
        if (rodada == null) {
            return new ParciaisDto(semRodada(temporada), null, null);
        }
        Retrato retrato = apuracao.retrato(rodada);
        Map<Long, List<Escalado>> escalados = consultas.escalados(rodada.getId());
        TimeParcialDto meuTime = times.findByUsuarioId(eu.id())
                .map(t -> time(t, rodada, retrato, escalados.getOrDefault(t.getId(), List.of()))).orElse(null);
        return new ParciaisDto(cabecalho(rodada, retrato), meuTime, liga(eu, ligaId, rodada, retrato, escalados));
    }

    /** Todos os atletas que pontuaram na rodada. */
    public AtletasParciaisDto atletas() {
        Temporada temporada = catalogo.temporada(null);
        return rodada(temporada).map(rodada -> {
            Retrato retrato = apuracao.retrato(rodada);
            return new AtletasParciaisDto(cabecalho(rodada, retrato), retrato.pontuados());
        }).orElseGet(() -> new AtletasParciaisDto(semRodada(temporada), List.of()));
    }

    /** Parcial do time de qualquer participante. */
    public ParcialDoTimeDto doTime(Long timeId) {
        Time time = times.findById(timeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Time " + timeId + " não encontrado"));
        Temporada temporada = catalogo.temporada(null);
        return rodada(temporada).map(rodada -> {
            Retrato retrato = apuracao.retrato(rodada);
            List<Escalado> escalados = consultas.escalados(rodada.getId()).getOrDefault(timeId, List.of());
            return new ParcialDoTimeDto(cabecalho(rodada, retrato), time(time, rodada, retrato, escalados));
        }).orElseGet(() -> new ParcialDoTimeDto(semRodada(temporada), null));
    }

    /** Rodada das parciais: a atual ou, com o mercado dela aberto, a última consolidada. */
    private Optional<Rodada> rodada(Temporada temporada) {
        Optional<Rodada> atual = rodadas.findFirstByTemporadaAndStatusNotOrderByNumeroAsc(temporada,
                StatusRodada.CONSOLIDADA);
        if (atual.isPresent() && !mercado.mercadoAberto(atual.get())) {
            return atual;
        }
        return consultas.ultimaConsolidada(temporada.getId()).flatMap(rodadas::findById);
    }

    private static RodadaParcialDto semRodada(Temporada temporada) {
        return new RodadaParcialDto(temporada.getAno(), null, null, false, null);
    }

    private static RodadaParcialDto cabecalho(Rodada rodada, Retrato retrato) {
        return new RodadaParcialDto(rodada.getTemporada().getAno(), rodada.getNumero(), rodada.getStatus(),
                emAndamento(rodada), retrato.atualizadoEm());
    }

    private static boolean emAndamento(Rodada rodada) {
        return rodada.getStatus() != StatusRodada.CONSOLIDADA;
    }

    private TimeParcialDto time(Time time, Rodada rodada, Retrato retrato, List<Escalado> escalados) {
        List<AtletaParcialDto> atletas = new ArrayList<>();
        List<AtletaParcialDto> reservas = new ArrayList<>();
        for (Escalado e : escalados) {
            (e.reserva() ? reservas : atletas).add(retrato.parcial(e.atleta(), false));
        }
        Substituicoes.Resultado efetivo = efetivo(retrato, escalados, atletas, reservas);
        // A braçadeira fica com quem conta para o time: o capitão ou o reserva que entrou no lugar dele.
        if (efetivo.capitao() != null) {
            atletas.replaceAll(a -> comCapitao(retrato, escalados, a, efetivo.capitao()));
            reservas.replaceAll(a -> comCapitao(retrato, escalados, a, efetivo.capitao()));
        }
        BigDecimal pontos = emAndamento(rodada)
                ? retrato.calculadora().pontosTime(efetivo.pontuam(), efetivo.capitao())
                : consultas.pontosFinais(time.getId(), rodada.getId()).orElse(BigDecimal.ZERO);
        int jogaram = (int) atletas.stream().filter(a -> TERMINOU.contains(a.situacao())).count();
        return new TimeParcialDto(time.getId(), time.getNome(),
                escalados.isEmpty() ? null : escalados.getFirst().esquema(), pontos, jogaram, atletas, reservas,
                efetivo.trocas().stream().map(t -> new SubstituicaoDto(t.saiu(), t.entrou(), t.luxo())).toList());
    }

    private static AtletaParcialDto comCapitao(Retrato retrato, List<Escalado> escalados, AtletaParcialDto parcial,
            Long capitao) {
        if (!capitao.equals(parcial.id())) {
            return parcial;
        }
        return escalados.stream().filter(e -> e.atleta().id() == parcial.id()).findFirst()
                .map(e -> retrato.parcial(e.atleta(), true)).orElse(parcial);
    }

    private static BigDecimal pontos(Retrato retrato, List<Escalado> escalados) {
        List<AtletaParcialDto> atletas = new ArrayList<>();
        List<AtletaParcialDto> reservas = new ArrayList<>();
        for (Escalado e : escalados) {
            (e.reserva() ? reservas : atletas).add(retrato.parcial(e.atleta(), false));
        }
        Substituicoes.Resultado efetivo = efetivo(retrato, escalados, atletas, reservas);
        return retrato.calculadora().pontosTime(efetivo.pontuam(), efetivo.capitao());
    }

    /**
     * Quem pontua para o time agora, com as reservas (#55) como na consolidação: o titular sai se já está fora
     * (não entrou em campo ou o clube não joga) e o reserva entra se já jogou e fez mais pontos.
     */
    private static Substituicoes.Resultado efetivo(Retrato retrato, List<Escalado> escalados,
            List<AtletaParcialDto> atletas, List<AtletaParcialDto> reservas) {
        Map<Long, Escalado> porId = new HashMap<>();
        escalados.forEach(e -> porId.put(e.atleta().id(), e));
        Long capitao = escalados.isEmpty() ? null : escalados.getFirst().capitaoId();
        // Reserva de luxo (#33): só depois que todos os titulares da posição terminaram o jogo; antes disso o
        // titular que ainda vai jogar não pode ser comparado.
        Long luxo = reservas.stream().filter(r -> porId.get(r.id()).luxo())
                .filter(r -> atletas.stream().filter(a -> a.posicao().equals(r.posicao()))
                        .allMatch(a -> TERMINOU.contains(a.situacao())))
                .map(AtletaParcialDto::id).findFirst().orElse(null);
        return Substituicoes.aplicar(
                atletas.stream().map(a -> escalado(retrato, porId.get(a.id()), a)).toList(),
                reservas.stream().map(a -> escalado(retrato, porId.get(a.id()), a)).toList(),
                capitao, luxo);
    }

    private static Substituicoes.Escalado escalado(Retrato retrato, Escalado e, AtletaParcialDto parcial) {
        return new Substituicoes.Escalado(parcial.id(), parcial.posicao(), retrato.pontosParaTime(e.atleta()),
                FORA.contains(parcial.situacao()), parcial.situacao() == Situacao.JOGOU);
    }

    private LigaParcialDto liga(UsuarioLogado eu, Long ligaId, Rodada rodada, Retrato retrato,
            Map<Long, List<Escalado>> escalados) {
        Long id;
        String nome;
        if (ligaId != null) {
            Liga liga = ligas.acessivel(ligaId, eu);
            id = liga.getId();
            nome = liga.getNome();
        } else {
            List<LigaDto> minhas = ligas.minhas(eu.id());
            if (minhas.isEmpty()) {
                return null;
            }
            id = minhas.getFirst().id();
            nome = minhas.getFirst().nome();
        }
        List<LinhaRankingDto> linhas;
        if (emAndamento(rodada)) {
            Map<Long, BigDecimal> pontos = new HashMap<>();
            escalados.forEach((time, atletas) -> pontos.put(time, pontos(retrato, atletas)));
            linhas = rankings.comParciais(id, eu, rodada.getTemporada(), rodada.getNumero(), pontos);
        } else {
            linhas = rankings.ranking(id, eu, rodada.getTemporada().getAno(), rodada.getNumero()).linhas();
        }
        return new LigaParcialDto(id, nome, linhas);
    }
}
