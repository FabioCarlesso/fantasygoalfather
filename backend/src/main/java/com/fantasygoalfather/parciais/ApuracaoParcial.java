package com.fantasygoalfather.parciais;

import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.ingestao.scouts.ScoutsNaPartida;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio;
import com.fantasygoalfather.parciais.ConsultasParciais.AtletaCatalogo;
import com.fantasygoalfather.parciais.ConsultasParciais.PartidaRodada;
import com.fantasygoalfather.parciais.ConsultasParciais.Pontuacao;
import com.fantasygoalfather.parciais.ParciaisDtos.AtletaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.PartidaParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ScoutParcialDto;
import com.fantasygoalfather.parciais.ParciaisDtos.Situacao;
import com.fantasygoalfather.pontuacao.CalculadoraPontuacao;
import com.fantasygoalfather.pontuacao.PontuacaoService;
import com.fantasygoalfather.pontuacao.ScoutsAtleta;
import com.fantasygoalfather.regras.PartidaForaDaJanela;
import com.fantasygoalfather.rodada.CicloDtos.CicloDto;
import com.fantasygoalfather.rodada.CicloDtos.PartidaCicloDto;
import com.fantasygoalfather.rodada.CicloRodadaService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Pontos, scouts e situação dos atletas de uma rodada. São dados públicos, iguais para todos, e por isso os únicos
 * que ficam num cache curto em memória: escalações e o que é de cada usuário são lidos a cada consulta.
 */
@Component
class ApuracaoParcial {

    private static final String FORA_DA_JANELA = "FORA_DA_JANELA";

    private final ConsultasParciais consultas;
    private final ScoutsRepositorio scouts;
    private final PontuacaoService pontuacao;
    private final CicloRodadaService ciclo;
    private final Clock relogio;
    private final Duration validade;

    private volatile EmCache cache;

    ApuracaoParcial(ConsultasParciais consultas, ScoutsRepositorio scouts, PontuacaoService pontuacao,
            CicloRodadaService ciclo, Clock relogio, @Value("${app.parciais.cache}") Duration validade) {
        this.consultas = consultas;
        this.scouts = scouts;
        this.pontuacao = pontuacao;
        this.ciclo = ciclo;
        this.relogio = relogio;
        this.validade = validade;
    }

    private record EmCache(Long rodadaId, long expira, Retrato retrato) {
    }

    /** Rodada como estava na última consulta ao banco. */
    Retrato retrato(Rodada rodada) {
        EmCache atual = cache;
        if (atual != null && atual.rodadaId().equals(rodada.getId()) && System.nanoTime() - atual.expira() < 0) {
            return atual.retrato();
        }
        Retrato novo = montar(rodada);
        cache = new EmCache(rodada.getId(), System.nanoTime() + validade.toNanos(), novo);
        return novo;
    }

    private Retrato montar(Rodada rodada) {
        int ano = rodada.getTemporada().getAno();
        CicloDto estado = ciclo.estado(ano, rodada.getNumero(), true);
        Set<Long> foraDaJanela = new HashSet<>();
        for (PartidaCicloDto p : estado.detalhes()) {
            if (FORA_DA_JANELA.equals(p.situacao())) {
                foraDaJanela.add(p.id());
            }
        }
        List<PartidaRodada> partidas = consultas.partidas(rodada.getId());
        Map<Long, ScoutsNaPartida> doAtleta = new HashMap<>();
        Set<Long> comScouts = new HashSet<>();
        for (PartidaRodada partida : partidas) {
            for (ScoutsNaPartida s : scouts.daPartida(partida.id())) {
                comScouts.add(partida.id());
                doAtleta.putIfAbsent(s.atletaId(), s);
            }
        }
        Map<Long, Pontuacao> pontos = new HashMap<>();
        consultas.pontuacoes(rodada.getId()).forEach(p -> pontos.put(p.atleta().id(), p));
        return new Retrato(pontuacao.calculadora(ano), partidas, foraDaJanela, comScouts, doAtleta, pontos,
                estado.marcos().ultimaApuracaoEm(), relogio);
    }

    /** Estado público da rodada, de onde sai a parcial de qualquer atleta. */
    static final class Retrato {

        private final CalculadoraPontuacao calculadora;
        private final List<PartidaRodada> partidas;
        private final Set<Long> foraDaJanela;
        private final Set<Long> comScouts;
        private final Map<Long, ScoutsNaPartida> scouts;
        private final Map<Long, Pontuacao> pontos;
        private final Instant atualizadoEm;
        private final Clock relogio;

        Retrato(CalculadoraPontuacao calculadora, List<PartidaRodada> partidas, Set<Long> foraDaJanela,
                Set<Long> comScouts, Map<Long, ScoutsNaPartida> scouts, Map<Long, Pontuacao> pontos,
                Instant atualizadoEm, Clock relogio) {
            this.calculadora = calculadora;
            this.partidas = partidas;
            this.foraDaJanela = foraDaJanela;
            this.comScouts = comScouts;
            this.scouts = scouts;
            this.pontos = pontos;
            this.atualizadoEm = atualizadoEm;
            this.relogio = relogio;
        }

        CalculadoraPontuacao calculadora() {
            return calculadora;
        }

        Instant atualizadoEm() {
            return atualizadoEm;
        }

        /** Pontos que o atleta dá a um time, como na consolidação: 0 sem pontos ou sem preço na rodada. */
        BigDecimal pontosParaTime(AtletaCatalogo atleta) {
            Pontuacao p = pontos.get(atleta.id());
            return p == null || !atleta.noMercado() ? BigDecimal.ZERO : p.pontos();
        }

        /** Atletas com pontos na rodada, do maior para o menor. */
        List<AtletaParcialDto> pontuados() {
            return pontos.values().stream()
                    .sorted(Comparator.comparing(Pontuacao::pontos).reversed()
                            .thenComparing(p -> p.atleta().apelido()).thenComparing(p -> p.atleta().id()))
                    .map(p -> parcial(p.atleta(), false)).toList();
        }

        AtletaParcialDto parcial(AtletaCatalogo atleta, boolean capitao) {
            Pontuacao pontuado = pontos.get(atleta.id());
            PartidaRodada partida = partida(atleta, pontuado);
            boolean fora = partida != null && foraDaJanela.contains(partida.id());
            BigDecimal paraTime = pontosParaTime(atleta);
            BigDecimal noTime = calculadora.pontosTime(Map.of(atleta.id(), paraTime), capitao ? atleta.id() : null);
            return new AtletaParcialDto(atleta.id(), atleta.apelido(), atleta.posicao(), atleta.clube(),
                    partida == null ? null : new PartidaParcialDto(partida.casa(), partida.visitante(),
                            partida.placarCasa(), partida.placarVisitante(), partida.dataHora(), partida.status()),
                    situacao(atleta, pontuado, partida), fora, pontuado == null ? null : paraTime,
                    pontuado == null ? null : noTime, capitao, scouts(atleta, pontuado, partida, fora));
        }

        /** Jogo em que o atleta pontuou ou, se ainda não pontuou, o do clube atual. */
        private PartidaRodada partida(AtletaCatalogo atleta, Pontuacao pontuado) {
            if (pontuado != null) {
                return partidas.stream().filter(p -> p.id() == pontuado.partidaId()).findFirst().orElse(null);
            }
            Long clube = atleta.clubeId();
            return clube == null ? null : partidas.stream()
                    .filter(p -> p.casaId() == clube || p.visitanteId() == clube).findFirst().orElse(null);
        }

        private Situacao situacao(AtletaCatalogo atleta, Pontuacao pontuado, PartidaRodada partida) {
            ScoutsNaPartida dele = scouts.get(atleta.id());
            boolean entrou = dele != null && dele.entrouEmCampo();
            if (pontuado != null) {
                // Partida anulada (fora da janela) não conta como jogo, mas o atleta jogou.
                return pontuado.jogou() || entrou || CalculadoraPontuacao.TECNICO.equals(atleta.posicao())
                        ? Situacao.JOGOU : Situacao.NAO_ENTROU;
            }
            if (partida == null || partida.status() == StatusPartida.ADIADA
                    || partida.status() == StatusPartida.CANCELADA) {
                return Situacao.SEM_JOGO;
            }
            if (partida.status() == StatusPartida.ENCERRADA) {
                return comScouts.contains(partida.id()) && dele == null
                        && !CalculadoraPontuacao.TECNICO.equals(atleta.posicao())
                                ? Situacao.NAO_ENTROU : Situacao.AGUARDANDO_SCOUTS;
            }
            boolean comecou = partida.status() == StatusPartida.EM_ANDAMENTO
                    || partida.dataHora() != null && !relogio.instant().isBefore(partida.dataHora());
            return comecou ? Situacao.JOGANDO : Situacao.NAO_JOGOU_AINDA;
        }

        /** Scouts com os pontos de cada um, calculados pelo motor de pontuação um a um. */
        private List<ScoutParcialDto> scouts(AtletaCatalogo atleta, Pontuacao pontuado, PartidaRodada partida,
                boolean fora) {
            if (pontuado == null) {
                return List.of();
            }
            ScoutsAtleta base;
            if (CalculadoraPontuacao.TECNICO.equals(atleta.posicao())) {
                int vitoria = partida != null && partida.venceu(pontuado.clubeId()) ? 1 : 0;
                base = new ScoutsAtleta(atleta.id(), CalculadoraPontuacao.TECNICO, Map.of("V", vitoria), true);
            } else {
                ScoutsNaPartida dele = scouts.get(atleta.id());
                if (dele == null) {
                    return List.of();
                }
                base = dele.paraCalculo();
            }
            boolean anulada = fora && calculadora.regras().partidaForaDaJanela() == PartidaForaDaJanela.INVALIDA;
            List<ScoutParcialDto> lista = new ArrayList<>();
            base.scouts().forEach((codigo, quantidade) -> {
                BigDecimal valor = calculadora.pontosAtleta(new ScoutsAtleta(base.atletaId(), base.posicao(),
                        Map.of(codigo, quantidade), base.entrouEmCampo(), base.minutosJogados()));
                if (quantidade > 0 && valor.signum() != 0) {
                    lista.add(new ScoutParcialDto(codigo, quantidade, anulada ? BigDecimal.ZERO : valor));
                }
            });
            lista.sort(Comparator.comparing(ScoutParcialDto::pontos).reversed()
                    .thenComparing(ScoutParcialDto::codigo));
            return List.copyOf(lista);
        }
    }
}
