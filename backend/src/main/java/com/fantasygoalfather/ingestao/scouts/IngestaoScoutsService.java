package com.fantasygoalfather.ingestao.scouts;

import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.ingestao.ApiFootballCliente;
import com.fantasygoalfather.ingestao.ApiFootballCliente.Guardada;
import com.fantasygoalfather.ingestao.ApiFootballException;
import com.fantasygoalfather.ingestao.ApiFootballProperties;
import com.fantasygoalfather.ingestao.CotaEsgotadaException;
import com.fantasygoalfather.ingestao.GravacaoCatalogo;
import com.fantasygoalfather.ingestao.ProvedorDados.AtletaExterno;
import com.fantasygoalfather.ingestao.QuotaGuard;
import com.fantasygoalfather.ingestao.QuotaGuard.Prioridade;
import com.fantasygoalfather.ingestao.scouts.ConversorScouts.JogadorApi;
import com.fantasygoalfather.ingestao.scouts.ConversorScouts.ScoutsJogador;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio.AtletaMapeado;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio.EstadoBusca;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio.Linha;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio.PartidaInfo;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Ingestão de scouts da API-Football (#16): busca {@code fixtures/players} (e {@code fixtures/events} só
 * quando o placar indica gol contra), converte com o {@link ConversorScouts} e grava em
 * {@code participacao_partida} / {@code scout_atleta_partida}.
 *
 * <h2>Política de busca (docs/API-FOOTBALL.md)</h2>
 * <ul>
 *   <li>Só partidas encerradas, a partir de {@code primeiraBuscaApos} do início (~2 h após o fim).</li>
 *   <li>No máximo 2 buscas por partida: a primeira e a confirmação, que só acontece depois de
 *   {@code confirmacaoApos} do início (dia seguinte). Uma busca feita depois disso já é definitiva (o caso
 *   do backfill de partidas antigas: 1 busca só). Depois da definitiva, só o cache é lido.</li>
 *   <li>Os eventos são buscados junto com a busca dos jogadores, só quando necessários; se já estão no cache
 *   e são mais novos que os jogadores, o cache basta.</li>
 *   <li>Reprocessar ({@link #reprocessarRodada}) só lê o cache bruto: zero requisições.</li>
 *   <li>Sem cota (ou orçamento do backfill), o restante é adiado ({@link Situacao#ADIADA}), sem falhar.</li>
 * </ul>
 *
 * Atletas que aparecem na partida e ainda não estão no catálogo são criados (posição provisória da API, clube
 * da partida) e mapeados em {@code mapeamento_externo}, como na sincronização dos elencos.
 * <p>
 * Uma operação de cada vez (lote, partida, reprocessamento ou backfill): as demais recebem
 * {@link Situacao#IGNORADA}.
 */
@Service
public class IngestaoScoutsService {

    private static final Logger log = LoggerFactory.getLogger(IngestaoScoutsService.class);
    private static final String PLAYERS = "fixtures/players";
    private static final String EVENTS = "fixtures/events";

    /** Como terminou a ingestão de uma partida ou de um lote. */
    public enum Situacao {
        /** Scouts gravados (no lote: todas as partidas processadas). */
        CONCLUIDA,
        /**
         * Scouts gravados sem os GC: o placar indica gol contra e os eventos ainda não foram buscados (cota,
         * orçamento ou reprocessamento só do cache). A próxima ingestão busca só os eventos.
         */
        PARCIAL,
        /** Partida encerrada há pouco: a primeira busca ainda não é permitida. */
        AGUARDANDO,
        /** Partida não encerrada: nada a fazer. */
        NAO_ENCERRADA,
        /** Sem estatísticas no cache e sem como buscar (sem chave ou só reprocessamento). */
        SEM_DADOS,
        /** Cota ou orçamento atingido: fica para a próxima execução. */
        ADIADA,
        /** Erro da API ou da gravação (detalhe em {@code mensagem}). */
        FALHOU,
        /** Outra ingestão já estava rodando. */
        IGNORADA,
        /** O ADMIN deu a partida como pronta só com dados manuais: a API não é usada. */
        MANUAL
    }

    /**
     * Resultado de uma partida.
     *
     * @param requisicoes chamadas reais à API feitas para esta partida
     * @param atletas atletas com participação gravada
     * @param scouts linhas de scout da API gravadas
     * @param atletasCriados atletas que não estavam no catálogo e foram criados
     * @param definitiva as estatísticas não serão mais buscadas
     */
    public record ResultadoPartida(long partidaId, Situacao situacao, int requisicoes, int atletas, int scouts,
            int atletasCriados, boolean definitiva, List<String> avisos, String mensagem) {

        static ResultadoPartida de(long partidaId, Situacao situacao, String mensagem) {
            return new ResultadoPartida(partidaId, situacao, 0, 0, 0, 0, false, List.of(), mensagem);
        }
    }

    /** Resultado de um lote (rodada, reprocessamento ou backfill). */
    public record ResumoLote(String operacao, Integer temporada, Integer rodada, Situacao situacao, Instant inicio,
            Instant fim, int requisicoes, List<ResultadoPartida> partidas, String mensagem) {
    }

    /** Requisições que um lote ainda pode gastar (o backfill tem orçamento diário próprio). */
    static final class Orcamento {

        private final int limite;
        private int usadas;

        Orcamento(int limite) {
            this.limite = limite;
        }

        static Orcamento ilimitado() {
            return new Orcamento(Integer.MAX_VALUE);
        }

        void consumir() {
            if (usadas >= limite) {
                throw new CotaEsgotadaException("Orçamento de " + limite + " requisições atingido");
            }
            usadas++;
        }

        int usadas() {
            return usadas;
        }

        boolean esgotado() {
            return usadas >= limite;
        }
    }

    /** Como a partida é processada. */
    private enum Modo {
        /** Ingestão: busca na API quando a política permite. */
        INGERIR,
        /** Reprocessamento: só o cache. */
        SO_CACHE
    }

    private final ScoutsRepositorio repositorio;
    private final ApiFootballCliente api;
    private final GravacaoCatalogo catalogo;
    private final QuotaGuard quota;
    private final ScoutsProperties props;
    private final int temporadaPadrao;
    private final TransactionTemplate transacao;
    private final ReentrantLock emExecucao = new ReentrantLock();
    private volatile ResumoLote ultimoLote;

    IngestaoScoutsService(ScoutsRepositorio repositorio, ApiFootballCliente api, GravacaoCatalogo catalogo,
            QuotaGuard quota, ScoutsProperties props,
            ApiFootballProperties apiProps, TransactionTemplate transacao) {
        this.repositorio = repositorio;
        this.api = api;
        this.catalogo = catalogo;
        this.quota = quota;
        this.props = props;
        this.temporadaPadrao = apiProps.temporada();
        this.transacao = transacao;
    }

    /** Temporada da API-Football configurada ({@code app.api-football.temporada}). */
    public int temporadaPadrao() {
        return temporadaPadrao;
    }

    /**
     * Ingere uma partida sob demanda (prioridade de sincronização). Respeita a política de busca: pode não
     * fazer nenhuma requisição (cache) ou devolver {@link Situacao#AGUARDANDO}.
     *
     * @throws RecursoNaoEncontradoException se a partida não existe
     */
    public ResultadoPartida ingerirPartida(long partidaId) {
        return ingerirPartida(partidaId, Prioridade.SINCRONIZACAO);
    }

    /**
     * Igual a {@link #ingerirPartida(long)}, com a prioridade da cota escolhida. O ciclo da rodada (#18) usa
     * {@link Prioridade#CONSOLIDACAO}, que pode gastar a reserva.
     */
    public ResultadoPartida ingerirPartida(long partidaId, Prioridade prioridade) {
        if (!emExecucao.tryLock()) {
            return ResultadoPartida.de(partidaId, Situacao.IGNORADA, "Já existe uma ingestão de scouts em andamento");
        }
        try {
            return processar(partidaId, Modo.INGERIR, prioridade, Orcamento.ilimitado());
        } finally {
            emExecucao.unlock();
        }
    }

    /** Ingere todas as partidas de uma rodada (prioridade de sincronização), adiando o resto se a cota acabar. */
    public ResumoLote ingerirRodada(int temporada, int rodada) {
        return lote("ingestao-rodada", temporada, rodada, () -> repositorio.partidasDaRodada(temporada, rodada),
                Modo.INGERIR, Prioridade.SINCRONIZACAO, Orcamento.ilimitado());
    }

    /** Reconverte os scouts de uma rodada a partir do cache bruto, sem nenhuma requisição. */
    public ResumoLote reprocessarRodada(int temporada, int rodada) {
        return lote("reprocessamento-rodada", temporada, rodada,
                () -> repositorio.partidasDaRodada(temporada, rodada), Modo.SO_CACHE, Prioridade.BACKFILL,
                new Orcamento(0));
    }

    /** Reconverte os scouts de uma partida a partir do cache bruto, sem nenhuma requisição. */
    public ResultadoPartida reprocessarPartida(long partidaId) {
        if (!emExecucao.tryLock()) {
            return ResultadoPartida.de(partidaId, Situacao.IGNORADA, "Já existe uma ingestão de scouts em andamento");
        }
        try {
            return processar(partidaId, Modo.SO_CACHE, Prioridade.BACKFILL, new Orcamento(0));
        } finally {
            emExecucao.unlock();
        }
    }

    /**
     * Backfill da temporada configurada: partidas encerradas ainda não ingeridas (ou com confirmação/GC
     * pendente), da mais antiga para a mais nova, com prioridade BACKFILL, até gastar {@code orcamento}
     * requisições ou atingir a cota.
     */
    public ResumoLote backfill(int orcamento) {
        Instant agora = Instant.now();
        return lote("backfill", temporadaPadrao, null,
                () -> repositorio.pendentesDeBackfill(temporadaPadrao, agora.minus(props.primeiraBuscaApos()),
                        agora.minus(props.confirmacaoApos())),
                Modo.INGERIR, Prioridade.BACKFILL, new Orcamento(Math.max(0, orcamento)));
    }

    /** Se há uma ingestão rodando agora. */
    public boolean emAndamento() {
        return emExecucao.isLocked();
    }

    /** Último lote executado desde a subida do app. */
    public Optional<ResumoLote> ultimoLote() {
        return Optional.ofNullable(ultimoLote);
    }

    /**
     * Correção manual (origem MANUAL) dos scouts de um atleta numa partida. Nunca é sobrescrita pela API.
     *
     * @param scouts quantidade por código (0 zera o valor da API)
     * @param entrouEmCampo nulo mantém o valor atual (ou {@code true}, se o atleta ainda não tem participação)
     * @param minutos nulo mantém o valor atual
     */
    public List<ScoutsNaPartida> corrigirManual(long partidaId, long atletaId, Map<String, Integer> scouts,
            Boolean entrouEmCampo, Integer minutos) {
        if (repositorio.partida(partidaId).isEmpty()) {
            throw new RecursoNaoEncontradoException("Partida " + partidaId + " não encontrada");
        }
        if (!repositorio.atletaExiste(atletaId)) {
            throw new RecursoNaoEncontradoException("Atleta " + atletaId + " não encontrado");
        }
        Map<String, Integer> normalizados = new LinkedHashMap<>();
        Set<String> validos = repositorio.codigosValidos();
        for (Map.Entry<String, Integer> e : (scouts == null ? Map.<String, Integer>of() : scouts).entrySet()) {
            String codigo = e.getKey() == null ? "" : e.getKey().trim().toUpperCase(Locale.ROOT);
            if (!validos.contains(codigo)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Scout desconhecido: " + e.getKey());
            }
            if (e.getValue() == null || e.getValue() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Quantidade inválida para " + codigo + ": " + e.getValue());
            }
            normalizados.put(codigo, e.getValue());
        }
        if (minutos != null && minutos < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Minutos inválidos: " + minutos);
        }
        transacao.executeWithoutResult(s -> repositorio.gravarManual(partidaId, atletaId, normalizados,
                entrouEmCampo, minutos));
        log.info("Scouts do atleta {} na partida {} corrigidos manualmente: {}", atletaId, partidaId, normalizados);
        return repositorio.daPartida(partidaId).stream().filter(s -> s.atletaId() == atletaId).toList();
    }

    private ResumoLote lote(String operacao, Integer temporada, Integer rodada,
            Supplier<List<Long>> partidas, Modo modo, Prioridade prioridade, Orcamento orcamento) {
        Instant inicio = Instant.now();
        if (!emExecucao.tryLock()) {
            return new ResumoLote(operacao, temporada, rodada, Situacao.IGNORADA, inicio, Instant.now(), 0, List.of(),
                    "Já existe uma ingestão de scouts em andamento");
        }
        try {
            List<ResultadoPartida> resultados = new ArrayList<>();
            Situacao situacao = Situacao.CONCLUIDA;
            String mensagem = null;
            try {
                List<Long> ids = partidas.get();
                for (int i = 0; i < ids.size(); i++) {
                    long id = ids.get(i);
                    if (modo == Modo.INGERIR && orcamento.esgotado()) {
                        situacao = Situacao.ADIADA;
                        mensagem = "Orçamento atingido; " + (ids.size() - i) + " partida(s) para a próxima execução";
                        break;
                    }
                    ResultadoPartida r = processar(id, modo, prioridade, orcamento);
                    resultados.add(r);
                    if (r.situacao() == Situacao.ADIADA) {
                        situacao = Situacao.ADIADA;
                        mensagem = r.mensagem() + "; " + (ids.size() - i - 1) + " partida(s) para a próxima execução";
                        break;
                    }
                    if (r.situacao() == Situacao.FALHOU && situacao == Situacao.CONCLUIDA) {
                        situacao = Situacao.FALHOU;
                        mensagem = "Partida " + id + ": " + r.mensagem();
                    }
                }
            } catch (RuntimeException e) {
                situacao = Situacao.FALHOU;
                mensagem = e.getMessage();
                log.error("{} falhou", operacao, e);
            }
            int requisicoes = resultados.stream().mapToInt(ResultadoPartida::requisicoes).sum();
            ResumoLote resumo = new ResumoLote(operacao, temporada, rodada, situacao, inicio, Instant.now(),
                    requisicoes, List.copyOf(resultados), mensagem);
            log.info("Scouts {} (temporada {}, rodada {}): {} ({} partidas, {} requisições)", operacao, temporada,
                    rodada, situacao, resultados.size(), requisicoes);
            ultimoLote = resumo;
            return resumo;
        } finally {
            emExecucao.unlock();
        }
    }

    private ResultadoPartida processar(long partidaId, Modo modo, Prioridade prioridade, Orcamento orcamento) {
        PartidaInfo partida = repositorio.partida(partidaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Partida " + partidaId + " não encontrada"));
        if (partida.idExterno() == null) {
            return ResultadoPartida.de(partidaId, Situacao.FALHOU, "Partida sem mapeamento na API-Football");
        }
        if (partida.scoutsManuais()) {
            return ResultadoPartida.de(partidaId, Situacao.MANUAL,
                    "Partida pronta só com scouts manuais: devolva-a ao automático para usar a API");
        }
        int usadasAntes = orcamento.usadas();
        try {
            return processar(partida, modo, prioridade, orcamento);
        } catch (CotaEsgotadaException e) {
            log.warn("Scouts da partida {} adiados: {}", partidaId, e.getMessage());
            return new ResultadoPartida(partidaId, Situacao.ADIADA, orcamento.usadas() - usadasAntes, 0, 0, 0, false,
                    List.of(), e.getMessage());
        } catch (ApiFootballException e) {
            log.error("Scouts da partida {} falharam: {}", partidaId, e.getMessage());
            return new ResultadoPartida(partidaId, Situacao.FALHOU, orcamento.usadas() - usadasAntes, 0, 0, 0, false,
                    List.of(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Scouts da partida {} falharam", partidaId, e);
            return new ResultadoPartida(partidaId, Situacao.FALHOU, orcamento.usadas() - usadasAntes, 0, 0, 0, false,
                    List.of(), String.valueOf(e.getMessage()));
        }
    }

    private ResultadoPartida processar(PartidaInfo partida, Modo modo, Prioridade prioridade, Orcamento orcamento) {
        long id = partida.id();
        Map<String, String> parametros = Map.of("fixture", partida.idExterno());
        EstadoBusca estado = repositorio.estado(id);
        Instant agora = Instant.now();
        int usadasAntes = orcamento.usadas();

        boolean buscar = false;
        if (modo == Modo.INGERIR) {
            if (!StatusPartida.ENCERRADA.name().equals(partida.status())) {
                return ResultadoPartida.de(id, Situacao.NAO_ENCERRADA, "Partida " + partida.status());
            }
            Decisao decisao = decidir(partida, estado, agora);
            if (decisao == Decisao.AGUARDAR) {
                return ResultadoPartida.de(id, Situacao.AGUARDANDO, "Primeira busca permitida a partir de "
                        + partida.dataHora().toInstant().plus(props.primeiraBuscaApos()));
            }
            buscar = decisao == Decisao.BUSCAR && api.temChave();
        }

        JsonNode jogadores;
        Instant jogadoresEm;
        boolean definitiva = estado.definitiva();
        if (buscar) {
            orcamento.consumir();
            jogadores = api.get(PLAYERS, parametros, Duration.ZERO, prioridade);
            jogadoresEm = agora;
            definitiva = definitiva || estado.buscas() + 1 >= 2 || definitivaSeBuscadaEm(partida, agora);
            repositorio.registrarBusca(id, agora, definitiva);
        } else {
            Optional<Guardada> guardada = api.doCache(PLAYERS, parametros);
            if (guardada.isEmpty()) {
                return ResultadoPartida.de(id, Situacao.SEM_DADOS,
                        "Estatísticas fora do cache" + (modo == Modo.SO_CACHE ? "" : " e sem API_FOOTBALL_KEY"));
            }
            jogadores = guardada.get().corpo();
            jogadoresEm = guardada.get().buscadoEm();
        }

        Map<String, Integer> golsPorClube = golsPorClube(partida);
        JsonNode eventos = null;
        boolean eventosAdiados = false;
        if (ConversorScouts.precisaDeEventos(jogadores, golsPorClube)) {
            Optional<Guardada> guardados = api.doCache(EVENTS, parametros);
            boolean cacheAtual = guardados.isPresent() && !guardados.get().buscadoEm().isBefore(jogadoresEm);
            if (cacheAtual || (guardados.isPresent() && (modo == Modo.SO_CACHE || !api.temChave()))) {
                eventos = guardados.get().corpo();
            } else if (modo == Modo.INGERIR && api.temChave()) {
                try {
                    orcamento.consumir();
                    eventos = api.get(EVENTS, parametros, Duration.ZERO, prioridade);
                } catch (CotaEsgotadaException e) {
                    // Os jogadores já vieram: grava sem os GC e busca os eventos na próxima execução.
                    log.warn("Eventos da partida {} adiados: {}", id, e.getMessage());
                    eventos = guardados.map(Guardada::corpo).orElse(null);
                    eventosAdiados = true;
                }
            }
        }

        JsonNode comEventos = eventos;
        Conversao conversao = transacao.execute(s -> gravar(partida, jogadores, golsPorClube, comEventos));
        boolean pendentes = conversao.resultado().eventosAusentes() || eventosAdiados;
        repositorio.registrarConversao(id, Instant.now(), pendentes);
        boolean vazia = jogadores.path("response").isEmpty();
        Situacao situacao = vazia ? Situacao.SEM_DADOS : pendentes ? Situacao.PARCIAL : Situacao.CONCLUIDA;
        int requisicoes = orcamento.usadas() - usadasAntes;
        log.info("Scouts da partida {} ({}): {} atletas, {} scouts, {} requisições{}", id, partida.idExterno(),
                conversao.atletas(), conversao.scouts(), requisicoes, pendentes ? ", GC pendente" : "");
        return new ResultadoPartida(id, situacao, requisicoes, conversao.atletas(), conversao.scouts(),
                conversao.criados(), definitiva, conversao.resultado().avisos(),
                vazia ? "A API não tem estatísticas desta partida"
                        : pendentes ? "Placar indica gol contra, mas os eventos (GC) ainda não foram buscados" : null);
    }

    private enum Decisao {
        BUSCAR,
        CACHE,
        AGUARDAR
    }

    /** No máximo 2 buscas: a primeira ~2 h após o fim e a confirmação no dia seguinte. */
    private Decisao decidir(PartidaInfo partida, EstadoBusca estado, Instant agora) {
        if (estado.definitiva() || estado.buscas() >= 2) {
            return Decisao.CACHE;
        }
        Instant inicio = partida.dataHora() == null ? null : partida.dataHora().toInstant();
        if (estado.buscas() == 0) {
            return inicio != null && agora.isBefore(inicio.plus(props.primeiraBuscaApos()))
                    ? Decisao.AGUARDAR : Decisao.BUSCAR;
        }
        return definitivaSeBuscadaEm(partida, agora) ? Decisao.BUSCAR : Decisao.CACHE;
    }

    private boolean definitivaSeBuscadaEm(PartidaInfo partida, Instant quando) {
        return partida.dataHora() == null
                || !quando.isBefore(partida.dataHora().toInstant().plus(props.confirmacaoApos()));
    }

    private record Conversao(ConversorScouts.Resultado resultado, int atletas, int scouts, int criados) {
    }

    /** Garante os atletas no catálogo, converte e substitui os scouts da API da partida (numa transação). */
    private Conversao gravar(PartidaInfo partida, JsonNode jogadores, Map<String, Integer> golsPorClube,
            JsonNode eventos) {
        List<JogadorApi> lista = ConversorScouts.jogadores(jogadores);
        Map<String, AtletaMapeado> mapeados = repositorio.atletasMapeados(
                lista.stream().map(JogadorApi::idAtleta).collect(Collectors.toSet()));
        int criados = 0;
        Map<String, List<AtletaExterno>> novosPorClube = new LinkedHashMap<>();
        for (JogadorApi j : lista) {
            if (!mapeados.containsKey(j.idAtleta())) {
                novosPorClube.computeIfAbsent(j.idClube(), k -> new ArrayList<>())
                        .add(new AtletaExterno(j.idAtleta(), j.nome(), j.posicaoProvisoria(), j.fotoUrl()));
            }
        }
        if (!novosPorClube.isEmpty()) {
            for (Map.Entry<String, List<AtletaExterno>> e : novosPorClube.entrySet()) {
                criados += catalogo.garantirAtletas(Provedor.API_FOOTBALL, e.getKey(), e.getValue()).size();
            }
            mapeados = repositorio.atletasMapeados(lista.stream().map(JogadorApi::idAtleta).toList());
        }
        Map<String, AtletaMapeado> doCatalogo = mapeados;
        Function<String, String> posicao = idExterno -> {
            AtletaMapeado a = doCatalogo.get(idExterno);
            return a == null ? null : a.posicao();
        };
        ConversorScouts.Resultado resultado = ConversorScouts.converter(jogadores, eventos, golsPorClube, posicao,
                repositorio.minutosMinimosSg(partida.temporadaId()));
        Map<String, Long> clubePorExterno = new HashMap<>();
        if (partida.idExternoCasa() != null) {
            clubePorExterno.put(partida.idExternoCasa(), partida.clubeCasaId());
        }
        if (partida.idExternoVisitante() != null) {
            clubePorExterno.put(partida.idExternoVisitante(), partida.clubeVisitanteId());
        }
        List<Linha> linhas = new ArrayList<>();
        List<String> avisos = new ArrayList<>(resultado.avisos());
        for (ScoutsJogador j : resultado.jogadores()) {
            AtletaMapeado atleta = doCatalogo.get(j.idAtleta());
            if (atleta == null) {
                avisos.add("Jogador " + j.idAtleta() + " fora do catálogo (posição desconhecida): ignorado");
                continue;
            }
            linhas.add(new Linha(atleta.id(), clubePorExterno.get(j.idClube()), j.minutos(), j.entrouEmCampo(),
                    j.scouts()));
        }
        int scouts = repositorio.substituirDaApi(partida.id(), linhas);
        return new Conversao(new ConversorScouts.Resultado(resultado.jogadores(), resultado.eventosNecessarios(),
                resultado.eventosAusentes(), List.copyOf(avisos)), linhas.size(), scouts, criados);
    }

    /** Gols marcados por clube (id da API), pelo placar do catálogo. Vazio sem placar ou sem mapeamento. */
    private static Map<String, Integer> golsPorClube(PartidaInfo partida) {
        if (partida.placarCasa() == null || partida.placarVisitante() == null || partida.idExternoCasa() == null
                || partida.idExternoVisitante() == null) {
            return Map.of();
        }
        return Map.of(partida.idExternoCasa(), partida.placarCasa(), partida.idExternoVisitante(),
                partida.placarVisitante());
    }
}
