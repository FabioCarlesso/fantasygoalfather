package com.fantasygoalfather.rodada;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Ciclo da rodada ({@code app.ciclo.*}). Ver backend/README.md, "Ciclo da rodada", e docs/OPERACAO.md.
 *
 * @param jobsHabilitados liga os dois jobs agendados (desligados nos testes, que chamam o serviço direto)
 * @param intervaloFechamento intervalo do job leve, que fecha o mercado no horário e inicia a apuração (só
 *        consulta o banco; o mercado fecha com no máximo esse atraso)
 * @param intervaloApuracao intervalo do job de apuração (status das partidas, scouts, parciais e consolidação)
 * @param atrasoInicial espera entre a subida e a primeira execução de cada job
 * @param temporada ano da temporada do ciclo; vazio = a temporada marcada como atual
 * @param conferirStatusApos tempo após o início de uma partida a partir do qual a apuração confere se ela já
 *        terminou (uma requisição para a rodada inteira); o mesmo tempo da 1ª busca de scouts é o ideal
 * @param validadeStatus validade do cache da consulta de status da rodada: no máximo uma requisição por esse
 *        intervalo enquanto houver partida atrasada
 * @param aguardarConfirmacao consolidar só depois da busca definitiva dos scouts (confirmação ~24 h após o
 *        início de cada partida); {@code false}: basta a primeira busca (~2 h após o fim)
 * @param alertaAtraso alerta (uma vez) se a rodada continuar sem consolidar esse tempo depois do início da última
 *        partida válida
 * @param janelaMaxima sem rodada seguinte com jogos, a janela da rodada termina esse tempo depois do fechamento
 * @param travaMaxima tempo máximo que a trava do ShedLock fica presa se a instância morrer no meio do job
 */
@ConfigurationProperties("app.ciclo")
public record CicloProperties(
        @DefaultValue("true") boolean jobsHabilitados,
        @DefaultValue("1m") Duration intervaloFechamento,
        @DefaultValue("15m") Duration intervaloApuracao,
        @DefaultValue("1m") Duration atrasoInicial,
        Integer temporada,
        @DefaultValue("4h") Duration conferirStatusApos,
        @DefaultValue("1h") Duration validadeStatus,
        @DefaultValue("false") boolean aguardarConfirmacao,
        @DefaultValue("12h") Duration alertaAtraso,
        @DefaultValue("7d") Duration janelaMaxima,
        @DefaultValue("30m") Duration travaMaxima) {
}
