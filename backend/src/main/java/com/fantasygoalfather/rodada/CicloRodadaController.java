package com.fantasygoalfather.rodada;

import com.fantasygoalfather.rodada.CicloDtos.CicloDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Estado do ciclo da rodada atual para qualquer usuário logado. */
@RestController
@RequestMapping("/api/rodadas")
@Tag(name = "Ciclo da rodada", description = "Status da rodada atual: mercado, apuração e consolidação")
public class CicloRodadaController {

    private final CicloRodadaService ciclo;

    public CicloRodadaController(CicloRodadaService ciclo) {
        this.ciclo = ciclo;
    }

    @GetMapping("/ciclo")
    @Operation(summary = "Ciclo da rodada atual: status, fechamento do mercado, horários de cada passo e quantas "
            + "partidas já terminaram e foram apuradas")
    public CicloDto ciclo(@Parameter(description = "Ano da temporada; padrão: a temporada do ciclo")
            @RequestParam(required = false) Integer temporada) {
        return ciclo.estado(temporada, null, false);
    }
}
