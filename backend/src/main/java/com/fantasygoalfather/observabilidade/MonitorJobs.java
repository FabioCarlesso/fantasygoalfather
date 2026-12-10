package com.fantasygoalfather.observabilidade;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.Assert;

/**
 * Executa um job com log estruturado, registro em {@code execucao_job} e alerta imediato em caso de falha.
 * <p>
 * Uso num job agendado:
 * <pre>{@code
 * @Scheduled(cron = "0 0 6 * * *", zone = "America/Sao_Paulo")
 * void sincronizar() {
 *     monitor.executar("sync-api-football", () -> sincronizacao.rodar());
 * }
 * }</pre>
 * Durante a execução, o MDC carrega {@code job}, {@code execucao} (id da linha em {@code execucao_job}) e,
 * quando informada, {@code rodada}: todo log do job sai com esses campos no JSON de produção.
 * <p>
 * Uma falha é registrada, alertada na hora e <b>relançada</b>: quem chamou decide o que fazer (o agendador
 * do Spring só loga e segue para a próxima execução).
 * <p>
 * Para avisar quando o job não rodar no horário, registre o intervalo máximo entre execuções com
 * {@link #registrarAgenda(String, Duration)} ou em {@code app.observabilidade.jobs.<job>}.
 */
@Component
public class MonitorJobs {

    public static final String MDC_JOB = "job";
    public static final String MDC_EXECUCAO = "execucao";
    public static final String MDC_RODADA = "rodada";

    private static final Logger log = LoggerFactory.getLogger(MonitorJobs.class);

    private final ExecucaoJobRepository execucoes;
    private final Alertas alertas;
    private final TransactionTemplate novaTransacao;
    private final Map<String, Duration> agenda = new ConcurrentHashMap<>();

    MonitorJobs(
            ExecucaoJobRepository execucoes,
            Alertas alertas,
            PlatformTransactionManager transacoes,
            ObservabilidadeProperties props) {
        this.execucoes = execucoes;
        this.alertas = alertas;
        // Transação própria: o registro fica gravado mesmo se a transação de quem chamou for desfeita.
        this.novaTransacao = new TransactionTemplate(transacoes);
        this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        props.jobs().forEach(this::registrarAgenda);
    }

    /** Executa {@code tarefa} como o job {@code job}. Relança a exceção em caso de falha. */
    public void executar(String job, Runnable tarefa) {
        executar(job, null, tarefa);
    }

    /** Igual a {@link #executar(String, Runnable)}, com a rodada no registro e no MDC. */
    public void executar(String job, Integer rodada, Runnable tarefa) {
        Objects.requireNonNull(tarefa, "tarefa");
        executarComResultado(job, rodada, () -> {
            tarefa.run();
            return null;
        });
    }

    /** Executa {@code tarefa} como o job {@code job} e devolve o resultado. Relança a exceção em caso de falha. */
    public <T> T executarComResultado(String job, Integer rodada, Supplier<T> tarefa) {
        Assert.hasText(job, "O nome do job é obrigatório");
        Assert.isTrue(job.length() <= 60, "O nome do job tem no máximo 60 caracteres");
        Map<String, String> mdcAnterior = MDC.getCopyOfContextMap();
        long inicioNanos = System.nanoTime();
        Long id = registrarInicio(job, rodada);
        MDC.put(MDC_JOB, job);
        MDC.put(MDC_EXECUCAO, id == null ? "?" : id.toString());
        if (rodada != null) {
            MDC.put(MDC_RODADA, rodada.toString());
        }
        try {
            log.info("Job {} iniciado", job);
            T resultado = tarefa.get();
            long duracaoMs = Duration.ofNanos(System.nanoTime() - inicioNanos).toMillis();
            registrarFim(id, null);
            MDC.put("duracao_ms", Long.toString(duracaoMs));
            log.info("Job {} concluído em {} ms", job, duracaoMs);
            return resultado;
        } catch (RuntimeException | Error e) {
            long duracaoMs = Duration.ofNanos(System.nanoTime() - inicioNanos).toMillis();
            String erro = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
            registrarFim(id, erro);
            MDC.put("duracao_ms", Long.toString(duracaoMs));
            log.error("Job {} falhou após {} ms", job, duracaoMs, e);
            alertas.enviar("Falha no job " + job
                    + (rodada == null ? "" : " (rodada " + rodada + ")")
                    + (id == null ? "" : ", execução " + id)
                    + ": " + erro);
            throw e;
        } finally {
            restaurarMdc(mdcAnterior);
        }
    }

    /**
     * Avisa se o job ficar mais que {@code intervaloMaximo} sem iniciar (conferido a cada 5 min). Use uma folga
     * sobre o intervalo do agendamento: para um job diário, 26h.
     */
    public void registrarAgenda(String job, Duration intervaloMaximo) {
        Assert.hasText(job, "O nome do job é obrigatório");
        Assert.isTrue(intervaloMaximo != null && intervaloMaximo.isPositive(), "Intervalo máximo inválido");
        agenda.put(job, intervaloMaximo);
    }

    /** Jobs com agenda registrada e o intervalo máximo de cada um. */
    public Map<String, Duration> agenda() {
        return Map.copyOf(agenda);
    }

    private Long registrarInicio(String job, Integer rodada) {
        try {
            return novaTransacao.execute(s -> execucoes.save(new ExecucaoJob(job, rodada, OffsetDateTime.now())).getId());
        } catch (RuntimeException e) {
            // Sem banco o job ainda roda; a falha dele (se houver) ainda gera alerta.
            log.warn("Não foi possível registrar o início do job {}: {}", job, e.getMessage());
            return null;
        }
    }

    private void registrarFim(Long id, String erro) {
        if (id == null) {
            return;
        }
        try {
            novaTransacao.executeWithoutResult(s -> execucoes.findById(id).ifPresent(execucao -> {
                if (erro == null) {
                    execucao.concluir(OffsetDateTime.now());
                } else {
                    execucao.falhar(OffsetDateTime.now(), erro);
                }
            }));
        } catch (RuntimeException e) {
            log.warn("Não foi possível registrar o fim da execução {}: {}", id, e.getMessage());
        }
    }

    private static void restaurarMdc(Map<String, String> anterior) {
        if (anterior == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(new HashMap<>(anterior));
        }
    }
}
