package com.fantasygoalfather.observabilidade;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * Canais de alerta ({@code app.alertas.*}). Todos opcionais: sem nenhum, os alertas só vão para o log.
 *
 * @param prefixo    texto no início de cada alerta, para saber de qual ambiente ele veio
 * @param webhookUrl webhook do Discord ({@code APP_ALERTAS_WEBHOOK_URL})
 * @param telegram   bot do Telegram ({@code APP_ALERTAS_TELEGRAM_TOKEN} e {@code APP_ALERTAS_TELEGRAM_CHAT_ID})
 * @param timeout    tempo máximo de cada envio, para não segurar o job
 */
@ConfigurationProperties("app.alertas")
public record AlertasProperties(
        @DefaultValue("goalfather") String prefixo,
        String webhookUrl,
        @DefaultValue Telegram telegram,
        @DefaultValue("5s") Duration timeout) {

    public record Telegram(String token, String chatId, @DefaultValue("https://api.telegram.org") String apiUrl) {

        boolean configurado() {
            return StringUtils.hasText(token) && StringUtils.hasText(chatId);
        }
    }

    boolean discordConfigurado() {
        return StringUtils.hasText(webhookUrl);
    }
}
