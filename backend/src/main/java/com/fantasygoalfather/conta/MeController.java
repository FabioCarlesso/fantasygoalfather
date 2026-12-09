package com.fantasygoalfather.conta;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@Tag(name = "Conta")
public class MeController {

    private final ContaService contas;

    public MeController(ContaService contas) {
        this.contas = contas;
    }

    @GetMapping
    @Operation(summary = "Usuário logado (401 sem sessão)")
    public UsuarioDto me(@AuthenticationPrincipal OAuth2User principal) {
        return UsuarioDto.de(contas.buscarPorEmail(principal.getAttribute("email")));
    }
}
