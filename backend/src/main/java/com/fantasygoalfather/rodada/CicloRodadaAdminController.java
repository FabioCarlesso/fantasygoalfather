package com.fantasygoalfather.rodada;

import com.fantasygoalfather.admin.Auditoria;
import com.fantasygoalfather.rodada.CicloDtos.CicloDto;
import com.fantasygoalfather.rodada.CicloDtos.ResumoCicloDto;
import com.fantasygoalfather.rodada.CicloDtos.TransicaoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administração do ciclo da rodada (protegido por {@code /api/admin/**} no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/rodadas")
@Tag(name = "Admin · Ciclo da rodada", description = "Inspecionar e forçar o ciclo ABERTO → FECHADO → EM_APURACAO → "
        + "CONSOLIDADA")
public class CicloRodadaAdminController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada do ciclo";

    private final CicloRodadaService ciclo;

    public CicloRodadaAdminController(CicloRodadaService ciclo) {
        this.ciclo = ciclo;
    }

    @GetMapping("/ciclo")
    @Operation(summary = "Ciclo da rodada atual com as partidas e o que ainda impede a consolidação")
    public CicloDto atual(@Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return ciclo.estado(temporada, null, true);
    }

    @GetMapping("/{numero}/ciclo")
    @Operation(summary = "Ciclo de uma rodada com as partidas e o que ainda impede a consolidação")
    public CicloDto rodada(@PathVariable int numero,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return ciclo.estado(temporada, numero, true);
    }

    @PostMapping("/ciclo/avancar")
    @Operation(summary = "Roda o ciclo agora, como o job: fecha, inicia a apuração e, com apurar=true (padrão), "
            + "apura, consolida e abre a rodada seguinte quando der. 409 se o ciclo já está rodando")
    public ResumoCicloDto avancar(@RequestParam(defaultValue = "true") boolean apurar) {
        return auditado(ciclo.avancar(apurar));
    }

    @PostMapping("/{numero}/status")
    @Operation(summary = "Força uma transição da rodada atual: ABERTO→FECHADO, FECHADO→ABERTO (reabrir, com "
            + "fechamentoMercado no futuro), FECHADO→EM_APURACAO ou EM_APURACAO→CONSOLIDADA (consolida mesmo com "
            + "partidas pendentes e abre a seguinte). Transição inválida ou rodada que não é a atual: 409")
    public ResumoCicloDto transicionar(@PathVariable int numero,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Valid @RequestBody TransicaoRequest req) {
        return auditado(ciclo.transicionar(temporada, numero, req.status(), req.fechamentoMercado()));
    }

    @PostMapping("/{numero}/apuracao")
    @Operation(summary = "Apura a rodada agora (status das partidas, scouts e parciais), sem consolidar. Use depois "
            + "de corrigir scouts. Só com a rodada EM_APURACAO (409 fora disso)")
    public ResumoCicloDto apurar(@PathVariable int numero,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return auditado(ciclo.apurarAgora(temporada, numero));
    }

    @PostMapping("/{numero}/reprocessamento")
    @Operation(summary = "Recalcula a rodada depois de uma correção. EM_APURACAO: apura de novo. CONSOLIDADA: refaz "
            + "pontos, suspensões, preços e preços de compra da rodada seguinte e o resultado dos times; só a última "
            + "consolidada, com o mercado da seguinte aberto (senão 409)")
    public ResumoCicloDto reprocessar(@PathVariable int numero,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return auditado(ciclo.reprocessar(temporada, numero, null));
    }

    /** O que o ciclo fez, para a auditoria. */
    static ResumoCicloDto auditado(ResumoCicloDto resumo) {
        Auditoria.detalhar("EXECUTADO".equals(resumo.situacao()) ? String.join("; ", resumo.acoes())
                : resumo.situacao());
        return resumo;
    }
}
