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
import com.fantasygoalfather.parciais.ApuracaoParcial.Retrato;
import com.fantasygoalfather.parciais.ConsultasParciais.Escalado;
import com.fantasygoalfather.parciais.ParciaisDtos.AtletaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.AtletasParciaisDto;
import com.fantasygoalfather.parciais.ParciaisDtos.LigaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ParciaisDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ParcialDoTimeDto;
import com.fantasygoalfather.parciais.ParciaisDtos.RodadaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.Situacao;
import com.fantasygoalfather.parciais.ParciaisDtos.TimeParcialDto;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
        BigDecimal pontos = emAndamento(rodada) ? pontos(retrato, escalados)
                : consultas.pontosFinais(time.getId(), rodada.getId()).orElse(BigDecimal.ZERO);
        List<AtletaParcialDto> atletas = escalados.stream()
                .map(e -> retrato.parcial(e.atleta(), Long.valueOf(e.atleta().id()).equals(e.capitaoId())))
                .toList();
        int jogaram = (int) atletas.stream().filter(a -> TERMINOU.contains(a.situacao())).count();
        return new TimeParcialDto(time.getId(), time.getNome(),
                escalados.isEmpty() ? null : escalados.getFirst().esquema(), pontos, jogaram, atletas);
    }

    private static BigDecimal pontos(Retrato retrato, List<Escalado> escalados) {
        Map<Long, BigDecimal> titulares = new LinkedHashMap<>();
        Long capitao = null;
        for (Escalado e : escalados) {
            titulares.put(e.atleta().id(), retrato.pontosParaTime(e.atleta()));
            capitao = e.capitaoId();
        }
        return retrato.calculadora().pontosTime(titulares, titulares.containsKey(capitao) ? capitao : null);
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
