package com.fantasygoalfather.observabilidade;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Avisa quando um job com agenda registrada no {@link MonitorJobs} passou do intervalo máximo sem iniciar.
 * Um job que nunca rodou conta a partir da subida do app. Sai um alerta por atraso: o próximo só depois que o
 * job voltar a rodar e atrasar de novo.
 */
@Component
class VerificadorAgenda {

    private final MonitorJobs monitor;
    private final ExecucaoJobRepository execucoes;
    private final AlertasUnicos alertas;
    private final Instant subida = Instant.now();

    VerificadorAgenda(MonitorJobs monitor, ExecucaoJobRepository execucoes, AlertasUnicos alertas) {
        this.monitor = monitor;
        this.execucoes = execucoes;
        this.alertas = alertas;
    }

    /** Confere todos os jobs e devolve os atrasados. */
    List<String> verificar() {
        return verificar(Instant.now());
    }

    List<String> verificar(Instant agora) {
        List<String> atrasados = new ArrayList<>();
        for (Map.Entry<String, Duration> item : monitor.agenda().entrySet()) {
            String job = item.getKey();
            Duration intervaloMaximo = item.getValue();
            Optional<ExecucaoJob> ultima = execucoes.findFirstByJobOrderByInicioDescIdDesc(job);
            Instant referencia = ultima.map(e -> e.getInicio().toInstant()).orElse(subida);
            if (Duration.between(referencia, agora).compareTo(intervaloMaximo) <= 0) {
                continue;
            }
            atrasados.add(job);
            String chave = "atraso:" + job + ":" + ultima.map(e -> e.getId().toString()).orElse("nunca@" + subida);
            String situacao = ultima
                    .map(e -> "última execução " + e.getId() + " iniciada em " + e.getInicio() + " (" + e.getStatus() + ")")
                    .orElse("nenhuma execução desde a subida em " + subida);
            alertas.enviarUmaVez(chave, "Job " + job + " não rodou no horário: mais de " + intervaloMaximo
                    + " sem iniciar; " + situacao);
        }
        return atrasados;
    }

    /** Se o job está atrasado agora (para o painel). */
    boolean atrasado(String job, Instant agora) {
        Duration intervaloMaximo = monitor.agenda().get(job);
        if (intervaloMaximo == null) {
            return false;
        }
        Instant referencia = execucoes.findFirstByJobOrderByInicioDescIdDesc(job)
                .map(e -> e.getInicio().toInstant())
                .orElse(subida);
        return Duration.between(referencia, agora).compareTo(intervaloMaximo) > 0;
    }
}
