package com.fantasygoalfather.ingestao.scouts;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Ingestão de scouts ({@code app.api-football.scouts.*}). Ver "Validade por tipo de dado" em
 * docs/API-FOOTBALL.md: estatísticas de partida encerrada são buscadas uma vez ~2 h após o fim e uma
 * confirmação no dia seguinte; depois são imutáveis.
 *
 * @param primeiraBuscaApos tempo após o <b>início</b> da partida para a primeira busca (~2 h após o fim)
 * @param confirmacaoApos tempo após o início da partida a partir do qual a busca é definitiva: a segunda
 *        busca (confirmação) só acontece depois disso, e uma busca feita depois disso já é a última
 * @param backfill busca em segundo plano das partidas encerradas da temporada
 */
@ConfigurationProperties("app.api-football.scouts")
public record ScoutsProperties(
        @DefaultValue("4h") Duration primeiraBuscaApos,
        @DefaultValue("24h") Duration confirmacaoApos,
        @DefaultValue Backfill backfill) {

    /**
     * Backfill da temporada configurada ({@code app.api-football.temporada}).
     *
     * @param cron horário (cron do Spring, fuso de Brasília); {@code "-"} (padrão) desliga
     * @param orcamentoDiario requisições por dia (UTC) que o backfill pode gastar
     */
    public record Backfill(
            @DefaultValue("-") String cron,
            @DefaultValue("80") int orcamentoDiario) {

        public boolean ligado() {
            return cron != null && !cron.isBlank() && !"-".equals(cron.trim());
        }
    }
}
