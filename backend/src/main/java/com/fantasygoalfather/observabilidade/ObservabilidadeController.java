package com.fantasygoalfather.observabilidade;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Painel de operação para o ADMIN (protegido por {@code /api/admin/**} no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/observabilidade")
@Tag(name = "Observabilidade (admin)", description = "Últimas execuções dos jobs e consumo da cota da API-Football")
class ObservabilidadeController {

    private final MonitorJobs monitor;
    private final ExecucaoJobRepository execucoes;
    private final VerificadorAgenda agenda;
    private final VerificadorCota cota;
    private final AlertasProperties alertas;

    ObservabilidadeController(
            MonitorJobs monitor,
            ExecucaoJobRepository execucoes,
            VerificadorAgenda agenda,
            VerificadorCota cota,
            AlertasProperties alertas) {
        this.monitor = monitor;
        this.execucoes = execucoes;
        this.agenda = agenda;
        this.cota = cota;
        this.alertas = alertas;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Situação dos jobs, últimas execuções, consumo da cota e canais de alerta")
    Painel painel() {
        Instant agora = Instant.now();
        Map<String, Duration> agendados = monitor.agenda();
        TreeSet<String> nomes = new TreeSet<>(agendados.keySet());
        nomes.addAll(execucoes.jobsConhecidos());
        List<JobDto> jobs = nomes.stream()
                .map(job -> new JobDto(
                        job,
                        agendados.containsKey(job) ? agendados.get(job).toString() : null,
                        execucoes.findFirstByJobOrderByInicioDescIdDesc(job).map(ExecucaoDto::de).orElse(null),
                        agenda.atrasado(job, agora)))
                .toList();
        List<ExecucaoDto> ultimas = execucoes.findTop20ByOrderByInicioDescIdDesc().stream().map(ExecucaoDto::de).toList();
        CotaDto cotaDto = cota.situacao()
                .map(s -> new CotaDto(s.consumoHoje(), s.limiteDiario(), s.percentual(), s.percentualAlerta()))
                .orElse(null);
        CanaisDto canais = new CanaisDto(alertas.discordConfigurado(), alertas.telegram().configurado());
        return new Painel(jobs, ultimas, cotaDto, canais);
    }

    record Painel(List<JobDto> jobs, List<ExecucaoDto> ultimasExecucoes, CotaDto cota, CanaisDto alertas) {}

    /** {@code intervaloMaximo} em ISO-8601 (ex.: {@code PT26H}); nulo se o job não tem agenda registrada. */
    record JobDto(String job, String intervaloMaximo, ExecucaoDto ultimaExecucao, boolean atrasado) {}

    record ExecucaoDto(
            Long id,
            String job,
            Integer rodada,
            ExecucaoJob.Status status,
            OffsetDateTime inicio,
            OffsetDateTime fim,
            Long duracaoMs,
            String erro) {

        static ExecucaoDto de(ExecucaoJob e) {
            return new ExecucaoDto(
                    e.getId(), e.getJob(), e.getRodada(), e.getStatus(), e.getInicio(), e.getFim(), e.getDuracaoMs(),
                    e.getErro());
        }
    }

    /** Nulo no painel enquanto não há guarda de cota. */
    record CotaDto(int consumoHoje, int limiteDiario, int percentual, int percentualAlerta) {}

    record CanaisDto(boolean discord, boolean telegram) {}
}
