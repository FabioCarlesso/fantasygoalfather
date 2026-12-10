package com.fantasygoalfather.ingestao;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sincronização diária com a API-Football. Horário em {@code app.api-football.sincronizacao.cron}
 * (fuso de Brasília); {@code "-"} desliga o agendamento (testes).
 */
@Component
class SincronizacaoJob {

    private final SincronizacaoService sincronizacao;

    SincronizacaoJob(SincronizacaoService sincronizacao) {
        this.sincronizacao = sincronizacao;
    }

    @Scheduled(cron = "${app.api-football.sincronizacao.cron:0 0 6 * * *}", zone = "America/Sao_Paulo")
    void executar() {
        sincronizacao.sincronizar();
    }
}
