package com.fantasygoalfather.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Envio real por HTTP para um servidor local que faz o papel do Discord e do Telegram. */
class AlertasWebhookTests {

    private HttpServer servidor;
    private final List<String> recebidos = new CopyOnWriteArrayList<>();
    private volatile int statusResposta = 204;

    @BeforeEach
    void subir() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            String corpo = new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            recebidos.add(troca.getRequestMethod() + " " + troca.getRequestURI().getPath() + " "
                    + troca.getRequestHeaders().getFirst("Content-Type") + " " + corpo);
            troca.sendResponseHeaders(statusResposta, -1);
            troca.close();
        });
        servidor.start();
    }

    @AfterEach
    void derrubar() {
        servidor.stop(0);
    }

    private String base() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private AlertasWebhook alertas(String webhook, String token, String chatId) {
        AlertasProperties props = new AlertasProperties(
                "teste", webhook, new AlertasProperties.Telegram(token, chatId, base()), Duration.ofSeconds(2));
        return new AlertasWebhook(props, RestClient.builder());
    }

    @Test
    void enviaParaODiscordNoFormatoDoWebhook() {
        alertas(base() + "/api/webhooks/1/abc", null, null).enviar("Falha no job \"sync\"");

        assertThat(recebidos).containsExactly(
                "POST /api/webhooks/1/abc application/json {\"content\":\"[teste] Falha no job \\\"sync\\\"\"}");
    }

    @Test
    void enviaParaOTelegramComTokenEChat() {
        alertas(null, "123:ABC", "-100").enviar("oi");

        assertThat(recebidos).hasSize(1);
        assertThat(recebidos.get(0))
                .startsWith("POST /bot123:ABC/sendMessage application/json")
                .contains("\"chat_id\":\"-100\"")
                .contains("\"text\":\"[teste] oi\"");
    }

    @Test
    void semCanalConfiguradoSoLoga() {
        assertThatNoException().isThrownBy(() -> alertas("", "", "").enviar("só no log"));
        assertThat(recebidos).isEmpty();
    }

    @Test
    void falhaNoEnvioNaoLancaExcecao() {
        statusResposta = 500;
        assertThatNoException().isThrownBy(() -> alertas(base() + "/hook", null, null).enviar("x"));
        assertThatNoException().isThrownBy(() -> alertas("http://127.0.0.1:1/fechado", null, null).enviar("x"));
    }

    @Test
    void mensagemLongaEhCortadaNoLimiteDoDiscord() {
        assertThat(AlertasWebhook.truncar("a".repeat(5000))).hasSize(AlertasWebhook.TAMANHO_MAXIMO);
        assertThat(AlertasWebhook.truncar("curta")).isEqualTo("curta");
    }
}
