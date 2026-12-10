package com.fantasygoalfather.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import com.fantasygoalfather.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.logback.StructuredLogEncoder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

/**
 * Perfil de produção sem nenhum canal de alerta: o app sobe, os logs saem em JSON (formato configurado em
 * {@code application-prod.yml}) com os campos do MDC e a falha de um job vira alerta no log. As variáveis do
 * Postgres do Railway são fictícias (o datasource vem do Testcontainers).
 * <p>
 * O Logback é configurado uma vez por JVM (pelo primeiro contexto de teste), então o teste liga um appender
 * próprio com o formato lido do perfil de produção, em vez de depender da saída do console.
 */
@SpringBootTest(
        properties = {
            "app.alertas.webhook-url=",
            "app.alertas.telegram.token=",
            "app.observabilidade.verificacoes-habilitadas=false",
            "PGHOST=ignorado",
            "PGDATABASE=ignorado",
            "PGUSER=ignorado",
            "PGPASSWORD=ignorado"
        })
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("prod")
class LogsEstruturadosTests {

    private static final Logger log = LoggerFactory.getLogger(LogsEstruturadosTests.class);

    @Autowired
    private MonitorJobs monitor;

    @Autowired
    private Environment env;

    private final ObjectMapper json = new ObjectMapper();
    private final ByteArrayOutputStream saida = new ByteArrayOutputStream();
    private OutputStreamAppender<ILoggingEvent> appender;

    @BeforeEach
    void ligarAppenderJson() {
        LoggerContext contexto = (LoggerContext) LoggerFactory.getILoggerFactory();
        StructuredLogEncoder encoder = new StructuredLogEncoder();
        encoder.setContext(contexto);
        encoder.setFormat(env.getProperty("logging.structured.format.console"));
        encoder.start();
        appender = new OutputStreamAppender<>();
        appender.setContext(contexto);
        appender.setEncoder(encoder);
        appender.setOutputStream(saida);
        appender.start();
        contexto.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
    }

    @AfterEach
    void desligarAppender() {
        LoggerContext contexto = (LoggerContext) LoggerFactory.getILoggerFactory();
        contexto.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(appender);
        appender.stop();
    }

    @Test
    void producaoUsaLogEstruturadoEcs() {
        assertThat(env.getProperty("logging.structured.format.console")).isEqualTo("ecs");
    }

    @Test
    void logDoJobSaiEmJsonComJobExecucaoERodada() throws Exception {
        monitor.executar("job-json", 7, () -> log.info("dentro do job"));

        JsonNode linha = linhaComMensagem("dentro do job");
        assertThat(linha.path("job").asText()).isEqualTo("job-json");
        assertThat(linha.path("rodada").asText()).isEqualTo("7");
        assertThat(linha.path("execucao").asText()).isNotBlank();
        assertThat(linha.path("log").path("level").asText()).isEqualTo("INFO");

        JsonNode fim = linhaComMensagem("Job job-json concluído");
        assertThat(fim.path("duracao_ms").asText()).isNotBlank();
    }

    @Test
    void falhaSemCanalConfiguradoViraAlertaNoLog() throws Exception {
        assertThatThrownBy(() -> monitor.executar("job-falho", () -> {
                    throw new IllegalStateException("boom");
                }))
                .isInstanceOf(IllegalStateException.class);

        JsonNode alerta = linhaComMensagem("ALERTA: [");
        assertThat(alerta.path("log").path("level").asText()).isEqualTo("ERROR");
        assertThat(alerta.path("message").asText()).contains("Falha no job job-falho").contains("boom");
        assertThat(alerta.path("job").asText()).isEqualTo("job-falho");
    }

    private JsonNode linhaComMensagem(String trecho) throws Exception {
        String texto = saida.toString(StandardCharsets.UTF_8);
        List<String> linhas = texto.lines().filter(l -> l.contains(trecho)).toList();
        assertThat(linhas).as("linha JSON com '%s' em:%n%s", trecho, texto).isNotEmpty();
        return json.readTree(linhas.get(linhas.size() - 1));
    }
}
