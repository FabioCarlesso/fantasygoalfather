package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.escalacao.CreditoDtos.CreditoDto;
import com.fantasygoalfather.escalacao.CreditoDtos.CreditosDto;
import com.fantasygoalfather.escalacao.CreditoDtos.CriarCreditoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Créditos de patrimônio pelo ADMIN (#64; protegido por {@code /api/admin/**} no SecurityConfig e auditado). */
@RestController
@RequestMapping("/api/admin/patrimonio/creditos")
@Tag(name = "Admin · Patrimônio", description = "Crédito de cartoletas igual para todos os times da temporada")
public class CreditoPatrimonioAdminController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada atual";

    private final CreditoPatrimonioService creditos;

    public CreditoPatrimonioAdminController(CreditoPatrimonioService creditos) {
        this.creditos = creditos;
    }

    @GetMapping
    @Operation(summary = "Créditos da temporada, a rodada em que um crédito novo valeria e quantos times o recebem")
    public CreditosDto listar(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return creditos.listar(temporada);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Dá o crédito a todos os times: vale a partir da rodada atual (mercado aberto) ou da "
            + "seguinte (fechado). Temporada encerrada: 409")
    public CreditoDto criar(@AuthenticationPrincipal UsuarioLogado eu,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Valid @RequestBody CriarCreditoRequest req) {
        return creditos.criar(temporada, req, eu.id());
    }

    @PostMapping("/{id}/estorno")
    @Operation(summary = "Estorna o crédito de todos os times. Já estornado ou rodada em apuração ou consolidada: "
            + "409")
    public CreditoDto estornar(@PathVariable Long id) {
        return creditos.estornar(id);
    }
}
