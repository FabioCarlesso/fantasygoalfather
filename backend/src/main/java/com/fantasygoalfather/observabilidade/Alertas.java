package com.fantasygoalfather.observabilidade;

/**
 * Envia um alerta para o grupo de administração (Discord e/ou Telegram).
 * <p>
 * Nunca lança exceção: uma falha no envio só é registrada no log. Sem canal configurado, o alerta vai só
 * para o log, em nível ERROR.
 */
public interface Alertas {

    void enviar(String mensagem);
}
