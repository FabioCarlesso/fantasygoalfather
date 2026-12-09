package com.fantasygoalfather.regras;

import com.fantasygoalfather.regras.RegrasDtos.AtualizarConfigRequest;
import com.fantasygoalfather.regras.RegrasDtos.AtualizarScoutRequest;
import com.fantasygoalfather.regras.RegrasDtos.ConfigDto;
import com.fantasygoalfather.regras.RegrasDtos.ScoutDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Edição das regras pelo ADMIN (protegido por {@code /api/admin/**} no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/regras")
@Tag(name = "Regras (admin)", description = "Edição de pesos e parâmetros; vale para os cálculos seguintes")
public class RegrasAdminController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada atual";

    private final RegrasService regras;

    public RegrasAdminController(RegrasService regras) {
        this.regras = regras;
    }

    @PutMapping("/config")
    @Operation(summary = "Atualiza os parâmetros do jogo da temporada")
    public ConfigDto atualizarConfig(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Valid @RequestBody AtualizarConfigRequest req) {
        return regras.atualizarConfig(temporada, req);
    }

    @PutMapping("/scouts/{codigo}")
    @Operation(summary = "Atualiza descrição, peso e posições de um scout")
    public ScoutDto atualizarScout(
            @PathVariable String codigo,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Valid @RequestBody AtualizarScoutRequest req) {
        return regras.atualizarScout(temporada, codigo, req);
    }
}
