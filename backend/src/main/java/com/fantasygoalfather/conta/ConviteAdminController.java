package com.fantasygoalfather.conta;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gestão da lista de convites. Restrito a ADMIN pelo SecurityConfig ({@code /api/admin/**}). */
@RestController
@RequestMapping("/api/admin/convites")
@Tag(name = "Admin · Convites")
public class ConviteAdminController {

    private final ContaService contas;

    public ConviteAdminController(ContaService contas) {
        this.contas = contas;
    }

    @GetMapping
    @Operation(summary = "Lista os convites, do mais recente ao mais antigo")
    public List<ConviteDto> listar() {
        return contas.listarConvites().stream().map(ConviteDto::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Convida um e-mail (409 se já convidado)")
    public ConviteDto convidar(
            @Valid @RequestBody NovoConviteRequest request, @AuthenticationPrincipal OAuth2User admin) {
        return ConviteDto.de(contas.convidar(request.email(), admin.getAttribute("email")));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove um convite (quem já entrou mantém a conta)")
    public void remover(@PathVariable Long id) {
        contas.removerConvite(id);
    }
}
