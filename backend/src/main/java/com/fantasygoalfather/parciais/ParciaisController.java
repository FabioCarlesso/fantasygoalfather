package com.fantasygoalfather.parciais;

import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.parciais.ParciaisDtos.AtletasParciaisDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ParciaisDto;
import com.fantasygoalfather.parciais.ParciaisDtos.ParcialDoTimeDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Parciais da rodada. */
@RestController
@RequestMapping("/api/parciais")
@Tag(name = "Parciais", description = "Pontos da rodada em andamento; com o mercado aberto, os da última consolidada")
public class ParciaisController {

    private final ParciaisService parciais;

    ParciaisController(ParciaisService parciais) {
        this.parciais = parciais;
    }

    @GetMapping
    @Operation(summary = "Meu time e a classificação da liga com a rodada somada")
    public ParciaisDto minhas(@AuthenticationPrincipal UsuarioLogado eu,
            @Parameter(description = "Liga do ranking; padrão: a minha primeira") @RequestParam(required = false)
            Long liga) {
        return parciais.parciais(eu, liga);
    }

    @GetMapping("/atletas")
    @Operation(summary = "Todos os atletas que pontuaram na rodada, do maior para o menor")
    public AtletasParciaisDto atletas() {
        return parciais.atletas();
    }

    @GetMapping("/times/{id}")
    @Operation(summary = "Parcial do time de um participante")
    public ParcialDoTimeDto doTime(@PathVariable Long id) {
        return parciais.doTime(id);
    }
}
