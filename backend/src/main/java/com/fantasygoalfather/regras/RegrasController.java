package com.fantasygoalfather.regras;

import com.fantasygoalfather.regras.RegrasDtos.RegrasDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Leitura das regras do jogo, para qualquer usuário autenticado. */
@RestController
@RequestMapping("/api/regras")
@Tag(name = "Regras", description = "Pesos dos scouts, esquemas e parâmetros do jogo")
public class RegrasController {

    private final RegrasService regras;

    public RegrasController(RegrasService regras) {
        this.regras = regras;
    }

    @GetMapping
    @Operation(summary = "Regras da temporada: configuração, scouts e esquemas")
    public RegrasDto regras(
            @Parameter(description = "Ano da temporada; padrão: a temporada atual")
            @RequestParam(required = false) Integer temporada) {
        return regras.buscar(temporada);
    }
}
