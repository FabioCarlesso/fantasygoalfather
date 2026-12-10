package com.fantasygoalfather.observabilidade;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Alertas que só podem sair uma vez por evento (cota do dia, atraso de um job). A chave do evento fica na
 * tabela {@code alerta_enviado}, então o controle sobrevive a um redeploy. Com o banco fora do ar, o controle
 * fica em memória, para não repetir o alerta a cada requisição.
 */
@Component
public class AlertasUnicos {

    private static final Logger log = LoggerFactory.getLogger(AlertasUnicos.class);

    private final JdbcClient jdbc;
    private final Alertas alertas;
    private final Set<String> enviadosSemBanco = ConcurrentHashMap.newKeySet();

    AlertasUnicos(JdbcClient jdbc, Alertas alertas) {
        this.jdbc = jdbc;
        this.alertas = alertas;
    }

    /** Envia o alerta se a chave ainda não foi usada. Devolve se enviou. */
    public boolean enviarUmaVez(String chave, String mensagem) {
        boolean primeiraVez;
        if (chave.length() > 200) {
            chave = chave.substring(0, 200);
        }
        try {
            primeiraVez = jdbc.sql("INSERT INTO alerta_enviado (chave) VALUES (:chave) ON CONFLICT (chave) DO NOTHING")
                    .param("chave", chave)
                    .update() == 1;
        } catch (RuntimeException e) {
            log.warn("Não foi possível registrar o alerta {} no banco: {}", chave, e.getMessage());
            primeiraVez = enviadosSemBanco.add(chave);
        }
        if (primeiraVez) {
            alertas.enviar(mensagem);
        }
        return primeiraVez;
    }
}
