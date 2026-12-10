package com.fantasygoalfather.conta;

import com.fantasygoalfather.conta.ContaDtos.TrocarSenhaRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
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
    public UsuarioDto me(@AuthenticationPrincipal UsuarioLogado eu) {
        return UsuarioDto.de(contas.buscar(eu.id()));
    }

    @PostMapping("/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Troca a própria senha (a atual é obrigatória para quem já tem senha)")
    public void trocarSenha(@AuthenticationPrincipal UsuarioLogado eu, @Valid @RequestBody TrocarSenhaRequest request) {
        contas.trocarSenha(eu.id(), request.senhaAtual(), request.novaSenha());
    }
}
