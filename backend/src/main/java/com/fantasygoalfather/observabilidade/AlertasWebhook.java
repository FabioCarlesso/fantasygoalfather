package com.fantasygoalfather.observabilidade;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Alertas por webhook do Discord ({@code {"content": ...}}) e/ou bot do Telegram ({@code sendMessage}).
 * O envio é síncrono, com timeout curto: o alerta sai no mesmo instante da falha.
 */
@Component
class AlertasWebhook implements Alertas {

    private static final Logger log = LoggerFactory.getLogger(AlertasWebhook.class);

    /** Limite de caracteres de uma mensagem do Discord (o do Telegram é maior). */
    static final int TAMANHO_MAXIMO = 2000;

    private final AlertasProperties props;
    private final RestClient http;

    AlertasWebhook(AlertasProperties props, RestClient.Builder builder) {
        this.props = props;
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(props.timeout());
        fabrica.setReadTimeout(props.timeout());
        this.http = builder.requestFactory(fabrica).build();
        if (!props.discordConfigurado() && !props.telegram().configurado()) {
            log.warn("Nenhum canal de alerta configurado (APP_ALERTAS_WEBHOOK_URL ou APP_ALERTAS_TELEGRAM_*): "
                    + "os alertas só vão para o log");
        }
    }

    @Override
    public void enviar(String mensagem) {
        String texto = truncar("[" + props.prefixo() + "] " + mensagem);
        log.error("ALERTA: {}", texto);
        if (props.discordConfigurado()) {
            postar("Discord", props.webhookUrl(), Map.of("content", texto));
        }
        AlertasProperties.Telegram telegram = props.telegram();
        if (telegram.configurado()) {
            String url = telegram.apiUrl() + "/bot" + telegram.token() + "/sendMessage";
            postar("Telegram", url, Map.of("chat_id", telegram.chatId(), "text", texto));
        }
    }

    private void postar(String canal, String url, Map<String, String> corpo) {
        try {
            http.post().uri(url).contentType(MediaType.APPLICATION_JSON).body(corpo).retrieve().toBodilessEntity();
        } catch (RuntimeException e) {
            // Não loga a URL: ela contém o segredo do webhook ou o token do bot.
            log.error("Falha ao enviar alerta pelo {}: {}", canal, e.getClass().getSimpleName());
        }
    }

    static String truncar(String texto) {
        return texto.length() <= TAMANHO_MAXIMO ? texto : texto.substring(0, TAMANHO_MAXIMO - 1) + "…";
    }
}
