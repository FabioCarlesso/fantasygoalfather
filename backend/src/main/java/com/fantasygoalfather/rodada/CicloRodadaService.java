package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.ingestao.CotaEsgotadaException;
import com.fantasygoalfather.ingestao.QuotaGuard.Prioridade;
import com.fantasygoalfather.ingestao.SincronizacaoService;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResultadoPartida;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.Situacao;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService;
import com.fantasygoalfather.mercado.StatusAtletaService;
import com.fantasygoalfather.observabilidade.AlertasUnicos;
import com.fantasygoalfather.rodada.ApuracaoService.Janela;
import com.fantasygoalfather.rodada.ApuracaoService.Prontidao;
import com.fantasygoalfather.rodada.CicloDtos.CicloDto;
import com.fantasygoalfather.rodada.CicloDtos.MarcosDto;
import com.fantasygoalfather.rodada.CicloDtos.PartidaCicloDto;
import com.fantasygoalfather.rodada.CicloDtos.ResumoCicloDto;
import com.fantasygoalfather.rodada.CicloDtos.ResumoPartidasDto;
import com.fantasygoalfather.rodada.CicloRepositorio.LinhaPontuacao;
import com.fantasygoalfather.rodada.CicloRepositorio.Marco;
import com.fantasygoalfather.rodada.CicloRepositorio.Marcos;
import com.fantasygoalfather.rodada.CicloRepositorio.PartidaCiclo;
import com.fantasygoalfather.rodada.CicloRepositorio.RodadaInfo;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.javacrumbs.shedlock.core.ClockProvider;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockingTaskExecutor.TaskResult;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Ciclo da rodada (#18): ABERTO → FECHADO → EM_APURACAO → CONSOLIDADA → próxima rodada ABERTO, sem intervenção.
 *
 * <h2>Passos</h2>
 * <ol>
 *   <li><b>Fechamento</b> (ABERTO → FECHADO): no horário gravado na rodada ou, sem ele,
 *   {@code minutos_fechamento_mercado} antes do 1º jogo válido. O horário efetivo fica gravado na rodada.</li>
 *   <li><b>Início da apuração</b> (FECHADO → EM_APURACAO): no início do 1º jogo válido.</li>
 *   <li><b>Apuração</b> (a cada execução do job de apuração, em EM_APURACAO): confere o status das partidas
 *   atrasadas (1 requisição para a rodada, com cache), ingere os scouts das encerradas e recalcula as parciais em
 *   {@code pontuacao_atleta_rodada}.</li>
 *   <li><b>Consolidação</b> (EM_APURACAO → CONSOLIDADA), quando toda partida da janela está encerrada e com
 *   scouts (as de fora da janela não travam): pontos finais, {@code atleta_rodada.pontos}, suspensões por cartões,
 *   {@link CicloTimes#consolidar} e o status.</li>
 *   <li><b>Abertura da seguinte</b>: preços em {@code atleta_rodada} (mesmo preço, média e jogos atualizados),
 *   {@link ValorizacaoPrecos#valorizar}, fim dos status manuais da rodada anterior, status de suspensão, {@link CicloTimes#abrirRodada}, contundidos.</li>
 * </ol>
 *
 * <h2>Execução única e retomada</h2>
 * Toda execução (job ou ADMIN) segura a trava {@value #TRAVA} do ShedLock (tabela {@code shedlock}): com duas
 * instâncias, só uma roda. Cada passo grava em transações curtas e é idempotente: os pontos da rodada são
 * recalculados inteiros e substituídos, preços e suspensões usam {@code ON CONFLICT}, e a mudança de status só
 * acontece se o status ainda é o esperado. Se a execução cair no meio, a seguinte refaz o passo sem duplicar
 * nada: a consolidação só muda o status depois de tudo gravado, e a abertura interrompida (rodada anterior
 * consolidada, {@code ciclo_rodada.aberta_em} nulo) é retomada.
 */
@Service
public class CicloRodadaService {

    /** Nome da trava do ShedLock. */
    public static final String TRAVA = "ciclo-rodada";

    private static final Logger log = LoggerFactory.getLogger(CicloRodadaService.class);
    private static final int MAXIMO_PASSOS = 8;

    private final CicloRepositorio repositorio;
    private final ApuracaoService apuracao;
    private final SuspensaoService suspensao;
    private final SincronizacaoService sincronizacao;
    private final IngestaoScoutsService ingestao;
    private final StatusAtletaService statusAtletas;
    private final RodadaRepository rodadas;
    private final CatalogoService catalogo;
    private final ObjectProvider<CicloTimes> times;
    private final ObjectProvider<ValorizacaoPrecos> valorizacoes;
    private final AlertasUnicos alertas;
    private final LockingTaskExecutor travas;
    private final TransactionTemplate transacao;
    private final Clock relogio;
    private final CicloProperties props;
    private final EntityManager entidades;

    CicloRodadaService(CicloRepositorio repositorio, ApuracaoService apuracao, SuspensaoService suspensao,
            SincronizacaoService sincronizacao, IngestaoScoutsService ingestao, StatusAtletaService statusAtletas,
            RodadaRepository rodadas, CatalogoService catalogo, ObjectProvider<CicloTimes> times,
            ObjectProvider<ValorizacaoPrecos> valorizacoes, AlertasUnicos alertas, LockingTaskExecutor travas,
            PlatformTransactionManager transacoes, Clock relogio, CicloProperties props, EntityManager entidades) {
        this.repositorio = repositorio;
        this.apuracao = apuracao;
        this.suspensao = suspensao;
        this.sincronizacao = sincronizacao;
        this.ingestao = ingestao;
        this.statusAtletas = statusAtletas;
        this.rodadas = rodadas;
        this.catalogo = catalogo;
        this.times = times;
        this.valorizacoes = valorizacoes;
        this.alertas = alertas;
        this.travas = travas;
        this.transacao = new TransactionTemplate(transacoes);
        this.relogio = relogio;
        this.props = props;
        this.entidades = entidades;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Execução automática (jobs)
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Avança o ciclo da rodada atual tanto quanto o relógio permite: abertura pendente, fechamento, início da
     * apuração e, com {@code apurar}, apuração, consolidação e abertura da seguinte (e assim por diante).
     */
    public ResumoCicloDto avancar(boolean apurar) {
        return comTrava(() -> avancarSemTrava(apurar), () -> {
            log.info("Ciclo da rodada já em execução em outro lugar: execução ignorada");
            return new ResumoCicloDto("IGNORADO", null, null, null, List.of(), List.of());
        });
    }

    /**
     * Se há algo a fazer sem apuração (abertura pendente, fechamento ou início da apuração vencidos). Consulta
     * só o banco: o job leve a usa para não registrar uma execução por minuto.
     */
    public boolean haTransicaoVencida() {
        Instant agora = relogio.instant();
        Optional<RodadaInfo> atual = repositorio.rodadaAtual(temporada(null).getId());
        if (atual.isEmpty()) {
            return false;
        }
        RodadaInfo r = atual.get();
        return switch (r.status()) {
            case ABERTO -> aberturaPendente(r)
                    || apuracao.fechamento(r).map(f -> !agora.isBefore(f)).orElse(false);
            case FECHADO -> repositorio.primeiroJogoValido(r.id()).map(j -> !agora.isBefore(j)).orElse(false);
            default -> false;
        };
    }

    private ResumoCicloDto avancarSemTrava(boolean apurar) {
        Instant agora = relogio.instant();
        Temporada temporada = temporada(null);
        Optional<RodadaInfo> inicial = repositorio.rodadaAtual(temporada.getId());
        if (inicial.isEmpty()) {
            return new ResumoCicloDto("SEM_RODADA", temporada.getAno(), null, null, List.of(), List.of());
        }
        List<String> acoes = new ArrayList<>();
        List<String> pendencias = List.of();
        RodadaInfo atual = inicial.get();
        boolean apurou = false;
        for (int passo = 0; passo < MAXIMO_PASSOS; passo++) {
            atual = recarregar(atual);
            switch (atual.status()) {
                case ABERTO -> {
                    abrirSePendente(atual, agora, acoes);
                    Optional<Instant> fechamento = apuracao.fechamento(atual);
                    if (fechamento.isPresent() && !agora.isBefore(fechamento.get())) {
                        fechar(atual, fechamento.get(), agora, acoes);
                        continue;
                    }
                }
                case FECHADO -> {
                    Optional<Instant> primeiro = repositorio.primeiroJogoValido(atual.id());
                    if (primeiro.isPresent() && !agora.isBefore(primeiro.get())) {
                        iniciarApuracao(atual, agora, acoes);
                        continue;
                    }
                }
                case EM_APURACAO -> {
                    if (apurar && !apurou) {
                        apurou = true;
                        Apuracao resultado = apurar(atual, agora, acoes);
                        pendencias = resultado.pendencias();
                        if (resultado.pronta()) {
                            consolidar(atual, agora, acoes);
                            Optional<RodadaInfo> proxima = abrirProxima(atual, agora, acoes);
                            if (proxima.isPresent()) {
                                atual = proxima.get();
                                pendencias = List.of();
                                continue;
                            }
                        } else {
                            alertarAtraso(atual, resultado, agora);
                        }
                    }
                }
                case CONSOLIDADA -> {
                    // Fim da temporada: nada a fazer.
                }
            }
            break;
        }
        atual = recarregar(atual);
        return new ResumoCicloDto("EXECUTADO", atual.ano(), atual.numero(), atual.status(), List.copyOf(acoes),
                pendencias);
    }

    // ---------------------------------------------------------------------------------------------------------
    // ADMIN
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Força uma transição da rodada atual (validada pela {@link MaquinaEstadosRodada}). Para CONSOLIDADA, apura
     * (ingere o que puder) e consolida mesmo com pendências, e abre a rodada seguinte.
     *
     * @param novoFechamento só ao reabrir o mercado: novo horário de fechamento (no futuro)
     * @throws TransicaoInvalidaException transição não permitida, rodada que não é a atual ou fechamento no passado
     */
    public ResumoCicloDto transicionar(Integer ano, int numero, StatusRodada para, Instant novoFechamento) {
        return comTrava(() -> {
            Instant agora = relogio.instant();
            Temporada temporada = temporada(ano);
            RodadaInfo rodada = repositorio.rodada(temporada.getId(), numero).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Rodada " + numero + " de " + temporada.getAno()
                            + " não encontrada"));
            RodadaInfo atual = repositorio.rodadaAtual(temporada.getId()).orElseThrow();
            if (rodada.id() != atual.id()) {
                throw new TransicaoInvalidaException("Só a rodada atual (" + atual.numero()
                        + ") pode mudar de status; a rodada " + numero + " está " + rodada.status());
            }
            MaquinaEstadosRodada.validar(numero, rodada.status(), para);
            List<String> acoes = new ArrayList<>();
            List<String> pendencias = List.of();
            switch (para) {
                case FECHADO -> {
                    Instant fechamento = apuracao.fechamento(rodada).filter(f -> !f.isAfter(agora)).orElse(agora);
                    fechar(rodada, fechamento, agora, acoes);
                }
                case ABERTO -> reabrir(rodada, novoFechamento, agora, acoes);
                case EM_APURACAO -> iniciarApuracao(rodada, agora, acoes);
                case CONSOLIDADA -> {
                    Apuracao resultado = apurar(rodada, agora, acoes);
                    if (!resultado.pronta()) {
                        acoes.add("Consolidação forçada pelo ADMIN com pendências: " + resultado.pendencias());
                        log.warn("Rodada {} consolidada pelo ADMIN com pendências: {}", numero, resultado.pendencias());
                    }
                    consolidar(rodada, agora, acoes);
                    abrirProxima(rodada, agora, acoes);
                }
            }
            log.info("Rodada {} de {}: transição para {} forçada pelo ADMIN", numero, temporada.getAno(), para);
            RodadaInfo depois = recarregar(rodada);
            return new ResumoCicloDto("EXECUTADO", depois.ano(), depois.numero(), depois.status(), List.copyOf(acoes),
                    pendencias);
        });
    }

    /** Roda a apuração da rodada agora (status, scouts e parciais), sem consolidar. Só em EM_APURACAO. */
    public ResumoCicloDto apurarAgora(Integer ano, int numero) {
        return comTrava(() -> {
            Temporada temporada = temporada(ano);
            RodadaInfo rodada = repositorio.rodada(temporada.getId(), numero).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Rodada " + numero + " não encontrada"));
            if (rodada.status() != StatusRodada.EM_APURACAO) {
                throw new TransicaoInvalidaException("A rodada " + numero + " não está em apuração (" + rodada.status()
                        + ")");
            }
            List<String> acoes = new ArrayList<>();
            Apuracao resultado = apurar(rodada, relogio.instant(), acoes);
            return new ResumoCicloDto("EXECUTADO", rodada.ano(), numero, rodada.status(), List.copyOf(acoes),
                    resultado.pendencias());
        });
    }

    /**
     * Recalcula a rodada depois de uma correção do ADMIN, sob a trava do ciclo. Idempotente.
     * <ul>
     *   <li><b>EM_APURACAO</b>: reconverte os scouts guardados e apura de novo.</li>
     *   <li><b>CONSOLIDADA</b>: só a última, enquanto o mercado da seguinte está aberto (senão 409). Numa transação
     *   só: pontos, {@code atleta_rodada.pontos}, suspensões, média, jogos e preços da seguinte, status de
     *   suspensão, preço de compra das escalações já salvas na seguinte e os times. A rodada continua
     *   CONSOLIDADA.</li>
     * </ul>
     *
     * @param partidaId reconverter só os scouts desta partida; nulo: os da rodada inteira
     */
    public ResumoCicloDto reprocessar(Integer ano, int numero, Long partidaId) {
        return comTrava(() -> {
            Temporada temporada = temporada(ano);
            RodadaInfo rodada = repositorio.rodada(temporada.getId(), numero).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Rodada " + numero + " de " + temporada.getAno()
                            + " não encontrada"));
            return reprocessarSemTrava(rodada, partidaId);
        });
    }

    /** {@link #reprocessar(Integer, int, Long)} a rodada da partida, reconvertendo só os scouts dela. */
    public ResumoCicloDto reprocessarPartida(long partidaId) {
        return comTrava(() -> reprocessarSemTrava(rodadaDaPartida(partidaId), partidaId));
    }

    /**
     * Confere se a partida ainda pode ser corrigida: a rodada dela não foi consolidada ou é a última consolidada,
     * com o mercado da seguinte aberto (dá para reprocessar).
     *
     * @throws TransicaoInvalidaException se a correção não teria mais efeito
     */
    void exigirPartidaEditavel(long partidaId) {
        RodadaInfo rodada = rodadaDaPartida(partidaId);
        if (rodada.status() == StatusRodada.CONSOLIDADA) {
            impedimento(rodada, relogio.instant()).ifPresent(motivo -> {
                throw new TransicaoInvalidaException(motivo);
            });
        }
    }

    private RodadaInfo rodadaDaPartida(long partidaId) {
        return repositorio.rodadaDaPartida(partidaId).orElseThrow(
                () -> new RecursoNaoEncontradoException("Partida " + partidaId + " não encontrada"));
    }

    /** Por que a rodada não pode ser reprocessada; vazio se pode. */
    private Optional<String> impedimento(RodadaInfo rodada, Instant agora) {
        return switch (rodada.status()) {
            case EM_APURACAO -> Optional.empty();
            case ABERTO, FECHADO -> Optional.of("A rodada " + rodada.numero() + " ainda não está em apuração ("
                    + rodada.status() + ")");
            case CONSOLIDADA -> repositorio.rodada(rodada.temporadaId(), rodada.numero() + 1)
                    .filter(proxima -> proxima.status() != StatusRodada.ABERTO
                            || !apuracao.fechamento(proxima).map(agora::isBefore).orElse(true))
                    .map(proxima -> "A rodada " + rodada.numero() + " já foi consolidada e o mercado da rodada "
                            + proxima.numero() + " não está mais aberto: não dá mais para corrigi-la");
        };
    }

    private ResumoCicloDto reprocessarSemTrava(RodadaInfo rodada, Long partidaId) {
        Instant agora = relogio.instant();
        impedimento(rodada, agora).ifPresent(motivo -> {
            throw new TransicaoInvalidaException(motivo);
        });
        List<String> acoes = new ArrayList<>();
        boolean ocupada = partidaId != null
                ? ingestao.reprocessarPartida(partidaId).situacao() == Situacao.IGNORADA
                : ingestao.reprocessarRodada(rodada.ano(), rodada.numero()).situacao() == Situacao.IGNORADA;
        if (ocupada) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe uma ingestão de scouts em andamento; tente de novo em instantes");
        }
        List<String> pendencias = List.of();
        if (rodada.status() == StatusRodada.EM_APURACAO) {
            pendencias = apurar(rodada, agora, acoes).pendencias();
        } else {
            reprocessarConsolidada(rodada, agora, acoes);
        }
        log.info("Rodada {} de {} reprocessada pelo ADMIN", rodada.numero(), rodada.ano());
        return new ResumoCicloDto("EXECUTADO", rodada.ano(), rodada.numero(), rodada.status(), List.copyOf(acoes),
                pendencias);
    }

    private void reprocessarConsolidada(RodadaInfo rodada, Instant agora, List<String> acoes) {
        Optional<RodadaInfo> seguinte = repositorio.rodada(rodada.temporadaId(), rodada.numero() + 1);
        // Abertura da seguinte interrompida no meio: termina antes, para recalcular em cima dela.
        seguinte.ifPresent(s -> abrirSePendente(s, agora, acoes));
        List<LinhaPontuacao> linhas = apuracao.calcular(rodada, repositorio.partidas(rodada.id()),
                apuracao.janela(rodada));
        int amarelos = apuracao.config(rodada.temporadaId()).getAmarelosParaSuspensao();
        Integer liberados = transacao.execute(s -> {
            repositorio.travarEscalacoes();
            repositorio.substituirPontuacao(rodada.id(), linhas, false, agora);
            repositorio.gravarPontosNoMercado(rodada.id());
            repositorio.marcar(rodada.id(), Marco.ULTIMA_APURACAO, agora);
            int deixaramDeEstarSuspensos = 0;
            Rodada entidade = entidade(rodada.id());
            if (seguinte.isPresent()) {
                RodadaInfo proxima = seguinte.get();
                int suspensos = suspensao.recalcular(rodada, proxima, amarelos, agora);
                int precos = repositorio.criarPrecos(rodada, proxima);
                repositorio.desfazerValorizacao(rodada.id(), proxima.id());
                Rodada entidadeProxima = entidade(proxima.id());
                valorizacoes.orderedStream().forEach(v -> v.valorizar(entidade, entidadeProxima));
                // O resto lê por SQL: grava antes o que a valorização tiver mudado pelo JPA.
                entidades.flush();
                deixaramDeEstarSuspensos = suspensao.aplicarStatus(proxima.id());
                int compras = repositorio.atualizarPrecosDeCompra(proxima.id());
                acoes.add("Rodada " + proxima.numero() + ": " + precos + " preços, " + suspensos + " suspensões e "
                        + compras + " preços de compra recalculados");
            }
            times.orderedStream().forEach(t -> t.consolidar(entidade));
            return deixaramDeEstarSuspensos;
        });
        acoes.add("Rodada " + rodada.numero() + ": reprocessada (" + linhas.size() + " atletas)");
        if (seguinte.isPresent() && liberados != null && liberados > 0) {
            // Quem deixou de estar suspenso pode estar contundido.
            atualizarContundidos(seguinte.get());
        }
    }

    /** Estado do ciclo da rodada (padrão: a atual). {@code detalhado}: partidas e pendências (ADMIN). */
    public CicloDto estado(Integer ano, Integer numero, boolean detalhado) {
        Instant agora = relogio.instant();
        Temporada temporada = temporada(ano);
        RodadaInfo atual = repositorio.rodadaAtual(temporada.getId()).orElseThrow(
                () -> new RecursoNaoEncontradoException("Temporada " + temporada.getAno() + " ainda não tem rodadas"));
        RodadaInfo rodada = numero == null ? atual : repositorio.rodada(temporada.getId(), numero).orElseThrow(
                () -> new RecursoNaoEncontradoException("Rodada " + numero + " de " + temporada.getAno()
                        + " não encontrada"));
        Optional<Instant> fechamento = apuracao.fechamento(rodada);
        boolean aberto = rodada.status() == StatusRodada.ABERTO
                && fechamento.map(agora::isBefore).orElse(true);
        List<PartidaCiclo> partidas = repositorio.partidas(rodada.id());
        Janela janela = apuracao.janela(rodada);
        List<PartidaCicloDto> detalhes = partidas.stream().map(p -> new PartidaCicloDto(p.id(), p.dataHora(),
                p.status(), p.casa(), p.visitante(), p.placarCasa(), p.placarVisitante(),
                apuracao.prontidao(p, janela).name(), p.participacoes(), p.definitiva(), p.resultadoManual(),
                p.scoutsManuais())).toList();
        ResumoPartidasDto resumo = new ResumoPartidasDto(partidas.size(),
                (int) partidas.stream().filter(p -> p.status() == StatusPartida.ENCERRADA).count(),
                (int) detalhes.stream().filter(d -> Prontidao.PRONTA.name().equals(d.situacao())).count(),
                (int) detalhes.stream().filter(d -> Prontidao.FORA_DA_JANELA.name().equals(d.situacao())).count());
        Marcos m = repositorio.marcos(rodada.id());
        boolean ehAtual = rodada.id() == atual.id();
        Set<StatusRodada> transicoes = ehAtual ? MaquinaEstadosRodada.permitidas(rodada.status()) : Set.of();
        return new CicloDto(rodada.ano(), rodada.numero(), rodada.status(), ehAtual, aberto, fechamento.orElse(null),
                rodada.fechamentoMercado() == null && fechamento.isPresent(), agora,
                new MarcosDto(m.abertaEm(), m.fechadaEm(), m.apuracaoIniciadaEm(), m.ultimaApuracaoEm(),
                        m.consolidadaEm()),
                resumo, repositorio.contarPontuacoes(rodada.id()), transicoes,
                detalhado ? detalhes : null, detalhado ? pendencias(partidas, janela) : null,
                detalhado ? impedimento(rodada, agora).isEmpty() : null);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Passos
    // ---------------------------------------------------------------------------------------------------------

    private void fechar(RodadaInfo rodada, Instant fechamento, Instant agora, List<String> acoes) {
        boolean mudou = Boolean.TRUE.equals(transacao.execute(s -> {
            boolean ok = repositorio.mudarStatus(rodada.id(), StatusRodada.ABERTO, StatusRodada.FECHADO, fechamento,
                    true);
            if (ok) {
                repositorio.marcar(rodada.id(), Marco.FECHADA, agora);
            }
            return ok;
        }));
        if (mudou) {
            log.info("Rodada {}: mercado fechado (fechamento {})", rodada.numero(), fechamento);
            acoes.add("Rodada " + rodada.numero() + ": mercado fechado");
        }
    }

    private void reabrir(RodadaInfo rodada, Instant novoFechamento, Instant agora, List<String> acoes) {
        RodadaInfo semHorario = new RodadaInfo(rodada.id(), rodada.temporadaId(), rodada.ano(), rodada.numero(),
                rodada.status(), novoFechamento);
        Instant efetivo = apuracao.fechamento(semHorario).orElse(null);
        if (efetivo == null || !efetivo.isAfter(agora)) {
            throw new TransicaoInvalidaException("Para reabrir o mercado da rodada " + rodada.numero()
                    + ", informe um fechamentoMercado no futuro (o calculado é " + efetivo + ")");
        }
        transacao.executeWithoutResult(s -> repositorio.mudarStatus(rodada.id(), StatusRodada.FECHADO,
                StatusRodada.ABERTO, novoFechamento, true));
        log.info("Rodada {}: mercado reaberto pelo ADMIN até {}", rodada.numero(), efetivo);
        acoes.add("Rodada " + rodada.numero() + ": mercado reaberto até " + efetivo);
    }

    private void iniciarApuracao(RodadaInfo rodada, Instant agora, List<String> acoes) {
        boolean mudou = Boolean.TRUE.equals(transacao.execute(s -> {
            boolean ok = repositorio.mudarStatus(rodada.id(), StatusRodada.FECHADO, StatusRodada.EM_APURACAO, null,
                    false);
            if (ok) {
                repositorio.marcar(rodada.id(), Marco.APURACAO_INICIADA, agora);
            }
            return ok;
        }));
        if (mudou) {
            log.info("Rodada {}: apuração iniciada", rodada.numero());
            acoes.add("Rodada " + rodada.numero() + ": apuração iniciada");
        }
    }

    /** Resultado de uma apuração: se a rodada pode ser consolidada e o que falta. */
    private record Apuracao(boolean pronta, List<String> pendencias, Instant ultimoJogo) {
    }

    /**
     * Apuração: confere o status das partidas que já deviam ter terminado (1 requisição para a rodada inteira,
     * com cache de {@code app.ciclo.validade-status}), ingere os scouts das encerradas que ainda não estão prontos
     * e recalcula as parciais.
     */
    private Apuracao apurar(RodadaInfo rodada, Instant agora, List<String> acoes) {
        List<PartidaCiclo> partidas = repositorio.partidas(rodada.id());
        Janela janela = apuracao.janela(rodada);
        if (precisaConferirStatus(partidas, janela, agora)) {
            try {
                int atualizadas = sincronizacao.atualizarPartidasDaRodada(rodada.ano(), rodada.numero(),
                        props.validadeStatus(), Prioridade.CONSOLIDACAO);
                acoes.add("Rodada " + rodada.numero() + ": status de " + atualizadas + " partidas conferido");
            } catch (CotaEsgotadaException e) {
                log.warn("Status das partidas da rodada {} adiado: {}", rodada.numero(), e.getMessage());
            } catch (RuntimeException e) {
                log.error("Falha ao conferir o status das partidas da rodada {}: {}", rodada.numero(), e.getMessage());
            }
            partidas = repositorio.partidas(rodada.id());
            janela = apuracao.janela(rodada);
        }

        int ingeridas = 0;
        for (PartidaCiclo partida : partidas) {
            if (partida.status() != StatusPartida.ENCERRADA || !partida.mapeada() || apuracao.scoutsProntos(partida)) {
                continue;
            }
            ResultadoPartida r = ingestao.ingerirPartida(partida.id(), Prioridade.CONSOLIDACAO);
            if (r.situacao() == Situacao.ADIADA || r.situacao() == Situacao.IGNORADA) {
                log.warn("Scouts da rodada {} interrompidos na partida {}: {}", rodada.numero(), partida.id(),
                        r.mensagem());
                break;
            }
            if (r.situacao() == Situacao.FALHOU) {
                log.error("Scouts da partida {} falharam: {}", partida.id(), r.mensagem());
            }
            ingeridas++;
        }
        if (ingeridas > 0) {
            acoes.add("Rodada " + rodada.numero() + ": scouts de " + ingeridas + " partidas ingeridos");
            partidas = repositorio.partidas(rodada.id());
        }

        List<LinhaPontuacao> linhas = apuracao.calcular(rodada, partidas, janela);
        transacao.executeWithoutResult(s -> {
            repositorio.substituirPontuacao(rodada.id(), linhas, true, agora);
            repositorio.marcar(rodada.id(), Marco.ULTIMA_APURACAO, agora);
        });
        acoes.add("Rodada " + rodada.numero() + ": parciais de " + linhas.size() + " atletas");
        List<String> pendencias = pendencias(partidas, janela);
        Instant ultimoJogo = partidas.stream().filter(janela::contem).map(PartidaCiclo::dataHora)
                .max(Instant::compareTo).orElse(null);
        return new Apuracao(pendencias.isEmpty(), pendencias, ultimoJogo);
    }

    private boolean precisaConferirStatus(List<PartidaCiclo> partidas, Janela janela, Instant agora) {
        return partidas.stream().anyMatch(p -> janela.contem(p) && !p.resultadoManual()
                && (p.status() == StatusPartida.AGENDADA || p.status() == StatusPartida.EM_ANDAMENTO)
                && !agora.isBefore(p.dataHora().plus(props.conferirStatusApos())));
    }

    private List<String> pendencias(List<PartidaCiclo> partidas, Janela janela) {
        List<String> pendencias = new ArrayList<>();
        for (PartidaCiclo p : partidas) {
            Prontidao prontidao = apuracao.prontidao(p, janela);
            if (prontidao == Prontidao.NAO_ENCERRADA || prontidao == Prontidao.AGUARDANDO_SCOUTS) {
                pendencias.add("Partida " + p.id() + " (" + p.casa() + " x " + p.visitante() + ", " + p.dataHora()
                        + "): " + prontidao);
            }
        }
        return pendencias;
    }

    /**
     * Consolidação em duas transações. A 1ª grava os pontos finais, {@code atleta_rodada.pontos} e as suspensões
     * (tudo substituível); a 2ª chama {@link CicloTimes#consolidar} e só então muda o status. Uma falha em
     * qualquer ponto deixa a rodada EM_APURACAO, e a próxima execução refaz os dois passos sem duplicar.
     */
    private void consolidar(RodadaInfo rodada, Instant agora, List<String> acoes) {
        List<PartidaCiclo> partidas = repositorio.partidas(rodada.id());
        List<LinhaPontuacao> linhas = apuracao.calcular(rodada, partidas, apuracao.janela(rodada));
        Optional<RodadaInfo> proxima = repositorio.rodada(rodada.temporadaId(), rodada.numero() + 1);
        int amarelos = apuracao.config(rodada.temporadaId()).getAmarelosParaSuspensao();
        Integer suspensos = transacao.execute(s -> {
            repositorio.substituirPontuacao(rodada.id(), linhas, false, agora);
            repositorio.gravarPontosNoMercado(rodada.id());
            return proxima.map(p -> suspensao.calcular(rodada, p, amarelos, agora)).orElse(0);
        });
        transacao.executeWithoutResult(s -> {
            Rodada entidade = entidade(rodada.id());
            times.orderedStream().forEach(t -> t.consolidar(entidade));
            if (!repositorio.mudarStatus(rodada.id(), StatusRodada.EM_APURACAO, StatusRodada.CONSOLIDADA, null,
                    false)) {
                throw new IllegalStateException("Rodada " + rodada.numero() + " mudou de status durante a consolidação");
            }
            repositorio.marcar(rodada.id(), Marco.CONSOLIDADA, agora);
        });
        log.info("Rodada {} consolidada: {} atletas pontuados, {} suspensões", rodada.numero(), linhas.size(),
                suspensos);
        acoes.add("Rodada " + rodada.numero() + ": consolidada (" + linhas.size() + " atletas, " + suspensos
                + " suspensões)");
    }

    private Optional<RodadaInfo> abrirProxima(RodadaInfo consolidada, Instant agora, List<String> acoes) {
        Optional<RodadaInfo> proxima = repositorio.rodada(consolidada.temporadaId(), consolidada.numero() + 1);
        if (proxima.isEmpty()) {
            log.info("Rodada {} era a última da temporada {}", consolidada.numero(), consolidada.ano());
            acoes.add("Fim da temporada " + consolidada.ano());
            return Optional.empty();
        }
        abrir(consolidada, proxima.get(), agora, acoes);
        return proxima;
    }

    private boolean aberturaPendente(RodadaInfo rodada) {
        if (rodada.status() != StatusRodada.ABERTO || rodada.numero() <= 1
                || repositorio.marcos(rodada.id()).abertaEm() != null) {
            return false;
        }
        return repositorio.rodada(rodada.temporadaId(), rodada.numero() - 1)
                .map(anterior -> anterior.status() == StatusRodada.CONSOLIDADA)
                .orElse(false);
    }

    private void abrirSePendente(RodadaInfo rodada, Instant agora, List<String> acoes) {
        if (aberturaPendente(rodada)) {
            RodadaInfo anterior = repositorio.rodada(rodada.temporadaId(), rodada.numero() - 1).orElseThrow();
            abrir(anterior, rodada, agora, acoes);
        }
    }

    /**
     * Abertura do mercado da {@code proxima}: preços (e valorização), status de suspensão e
     * {@link CicloTimes#abrirRodada}. {@code ciclo_rodada.aberta_em} só é gravado no fim: se cair no meio, a
     * próxima execução refaz (idempotente). Os contundidos ({@code /injuries}) vêm depois e não travam o ciclo.
     */
    private void abrir(RodadaInfo consolidada, RodadaInfo proxima, Instant agora, List<String> acoes) {
        RodadaInfo atual = recarregar(proxima);
        if (atual.status() != StatusRodada.ABERTO) {
            log.warn("Rodada {} não está ABERTO ({}): abertura do mercado ignorada", atual.numero(), atual.status());
            return;
        }
        if (repositorio.marcos(atual.id()).abertaEm() != null) {
            return;
        }
        Integer precos = transacao.execute(s -> {
            int linhas = repositorio.criarPrecos(consolidada, atual);
            Rodada anterior = entidade(consolidada.id());
            Rodada seguinte = entidade(atual.id());
            valorizacoes.orderedStream().forEach(v -> v.valorizar(anterior, seguinte));
            statusAtletas.devolverManuais(atual.id());
            suspensao.aplicarStatus(atual.id());
            return linhas;
        });
        transacao.executeWithoutResult(s -> {
            Rodada seguinte = entidade(atual.id());
            times.orderedStream().forEach(t -> t.abrirRodada(seguinte));
            repositorio.marcar(atual.id(), Marco.ABERTA, agora);
        });
        log.info("Rodada {}: mercado aberto ({} preços)", atual.numero(), precos);
        acoes.add("Rodada " + atual.numero() + ": mercado aberto (" + precos + " preços)");
        atualizarContundidos(atual);
        // Suspenso prevalece sobre contundido (o atleta não joga de qualquer jeito, e a suspensão é certa).
        transacao.executeWithoutResult(s -> suspensao.aplicarStatus(atual.id()));
    }

    /** Contundidos da rodada ({@code /injuries}); uma falha não trava o ciclo. */
    private void atualizarContundidos(RodadaInfo rodada) {
        try {
            statusAtletas.atualizarContundidos(entidade(rodada.id()));
        } catch (RuntimeException e) {
            log.warn("Contundidos da rodada {} não atualizados: {}", rodada.numero(), e.getMessage());
        }
    }

    private void alertarAtraso(RodadaInfo rodada, Apuracao resultado, Instant agora) {
        if (resultado.ultimoJogo() == null || agora.isBefore(resultado.ultimoJogo().plus(props.alertaAtraso()))) {
            return;
        }
        alertas.enviarUmaVez("ciclo-atraso:" + rodada.id(), "Rodada " + rodada.numero() + " de " + rodada.ano()
                + " ainda não consolidou " + formatar(props.alertaAtraso()) + " após o último jogo. Pendências: "
                + resultado.pendencias() + ". Corrija os scouts ou force a consolidação em POST /api/admin/rodadas/"
                + rodada.numero() + "/status.");
    }

    // ---------------------------------------------------------------------------------------------------------
    // Apoio
    // ---------------------------------------------------------------------------------------------------------

    private <T> T comTrava(Supplier<T> tarefa) {
        return comTrava(tarefa, () -> {
            throw new CicloOcupadoException();
        });
    }

    private <T> T comTrava(Supplier<T> tarefa, Supplier<T> seOcupado) {
        LockConfiguration configuracao = new LockConfiguration(ClockProvider.now(), TRAVA, props.travaMaxima(),
                Duration.ZERO);
        TaskResult<T> resultado;
        try {
            resultado = travas.executeWithLock(tarefa::get, configuracao);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        return resultado.wasExecuted() ? resultado.getResult() : seOcupado.get();
    }

    /** Outra execução do ciclo (job ou ADMIN, nesta ou em outra instância) segura a trava. */
    public static class CicloOcupadoException extends ResponseStatusException {

        CicloOcupadoException() {
            super(HttpStatus.CONFLICT, "O ciclo da rodada já está em execução; tente de novo em instantes");
        }
    }

    private Temporada temporada(Integer ano) {
        return catalogo.temporada(ano != null ? ano : props.temporada());
    }

    private RodadaInfo recarregar(RodadaInfo rodada) {
        return repositorio.rodada(rodada.id()).orElseThrow();
    }

    private Rodada entidade(long id) {
        return rodadas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Rodada " + id));
    }

    private static String formatar(Duration duracao) {
        return duracao.toHours() + " h";
    }
}
