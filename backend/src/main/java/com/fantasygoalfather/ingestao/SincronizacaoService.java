package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.ingestao.ProvedorDados.AtletaExterno;
import com.fantasygoalfather.ingestao.ProvedorDados.ClubeExterno;
import com.fantasygoalfather.ingestao.ProvedorDados.PartidaExterna;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Sincronização do catálogo da temporada configurada ({@code app.api-football.temporada}) com a
 * API-Football: clubes (1 chamada), tabela inteira (1 chamada) e o elenco de cada clube (1 chamada por
 * clube). O cache bruto evita repetir chamadas para dados ainda válidos.
 * <p>
 * Ponto de entrada único: {@link #sincronizar()}, usado pelo job diário e pelo endpoint do ADMIN. Ao
 * atingir a reserva da cota, adia o restante (situação {@link Situacao#ADIADA}) sem falhar: o que já foi
 * buscado fica no cache e a próxima execução continua de onde parou.
 */
@Service
public class SincronizacaoService {

    private static final Logger log = LoggerFactory.getLogger(SincronizacaoService.class);

    /** Como terminou uma execução. */
    public enum Situacao {
        /** Tudo sincronizado. */
        CONCLUIDA,
        /** Cota atingida: o restante fica para a próxima execução. */
        ADIADA,
        /** Erro da API ou da gravação (detalhe em {@code mensagem}). */
        FALHOU,
        /** Outra sincronização já estava rodando. */
        IGNORADA
    }

    /** Resultado de uma execução. {@code requisicoes} são as chamadas reais à API (fora do cache). */
    public record Resumo(int temporada, Situacao situacao, Instant inicio, Instant fim, int clubes, int partidas,
            int atletas, int requisicoes, String mensagem) {
    }

    private final ProvedorDados provedor;
    private final ApiFootballProvider apiFootball;
    private final GravacaoCatalogo gravacao;
    private final QuotaGuard quota;
    private final ApiFootballProperties props;
    private final ReentrantLock emExecucao = new ReentrantLock();
    private volatile Resumo ultimo;

    SincronizacaoService(ApiFootballProvider provedor, GravacaoCatalogo gravacao, QuotaGuard quota,
            ApiFootballProperties props) {
        this.provedor = provedor;
        this.apiFootball = provedor;
        this.gravacao = gravacao;
        this.quota = quota;
        this.props = props;
    }

    /** Sincroniza clubes, tabela e elencos. Nunca lança exceção: o resultado diz como terminou. */
    public Resumo sincronizar() {
        int ano = props.temporada();
        Instant inicio = Instant.now();
        if (!emExecucao.tryLock()) {
            return new Resumo(ano, Situacao.IGNORADA, inicio, Instant.now(), 0, 0, 0, 0,
                    "Já existe uma sincronização em andamento");
        }
        try {
            int consumoAntes = quota.consumoHoje();
            int clubes = 0;
            int partidas = 0;
            int atletas = 0;
            Situacao situacao = Situacao.CONCLUIDA;
            String mensagem = null;
            List<String> falhas = new ArrayList<>();
            try {
                List<ClubeExterno> daLiga = provedor.clubes(ano);
                clubes = gravacao.gravarClubes(provedor.provedor(), daLiga);

                List<PartidaExterna> tabela = provedor.partidas(ano);
                partidas = gravacao.gravarPartidas(provedor.provedor(), ano, tabela);

                for (ClubeExterno clube : daLiga) {
                    try {
                        List<AtletaExterno> elenco = provedor.elenco(clube.id());
                        atletas += gravacao.gravarElenco(provedor.provedor(), clube, elenco);
                    } catch (ApiFootballException e) {
                        log.error("Falha ao sincronizar o elenco de {}: {}", clube.nome(), e.getMessage());
                        falhas.add(clube.nome() + ": " + e.getMessage());
                    }
                }
                if (!falhas.isEmpty()) {
                    situacao = Situacao.FALHOU;
                    mensagem = "Elencos com falha: " + String.join("; ", falhas);
                }
            } catch (CotaEsgotadaException e) {
                situacao = Situacao.ADIADA;
                mensagem = e.getMessage();
                log.warn("Sincronização da temporada {} adiada: {}", ano, e.getMessage());
            } catch (ApiFootballException e) {
                situacao = Situacao.FALHOU;
                mensagem = e.getMessage();
                log.error("Sincronização da temporada {} falhou: {}", ano, e.getMessage());
            } catch (RuntimeException e) {
                situacao = Situacao.FALHOU;
                mensagem = e.getMessage();
                log.error("Sincronização da temporada {} falhou", ano, e);
            }
            Resumo resumo = new Resumo(ano, situacao, inicio, Instant.now(), clubes, partidas, atletas,
                    Math.max(0, quota.consumoHoje() - consumoAntes), mensagem);
            log.info("Sincronização da temporada {}: {} ({} clubes, {} partidas, {} atletas, {} requisições)",
                    ano, situacao, clubes, partidas, atletas, resumo.requisicoes());
            ultimo = resumo;
            return resumo;
        } finally {
            emExecucao.unlock();
        }
    }

    /**
     * Atualiza status, data e placar das partidas de uma rodada com uma requisição
     * ({@code /fixtures?...&round=Regular Season - N}, servida do cache enquanto tiver menos que
     * {@code validade}). Usada pelo ciclo da rodada (#18) durante a apuração. Não passa pela trava da
     * sincronização completa: a gravação é idempotente.
     *
     * @return quantas partidas foram atualizadas
     * @throws CotaEsgotadaException se não há cota para a chamada
     * @throws ApiFootballException se a API responde com erro
     */
    public int atualizarPartidasDaRodada(int ano, int rodada, Duration validade, QuotaGuard.Prioridade prioridade) {
        List<PartidaExterna> partidas = apiFootball.partidasDaRodada(ano, rodada, validade, prioridade);
        return gravacao.gravarPartidas(apiFootball.provedor(), ano, partidas);
    }

    /** Se há uma sincronização rodando agora. */
    public boolean emAndamento() {
        return emExecucao.isLocked();
    }

    /** Resultado da última execução desde a subida do app. */
    public Optional<Resumo> ultimo() {
        return Optional.ofNullable(ultimo);
    }
}
