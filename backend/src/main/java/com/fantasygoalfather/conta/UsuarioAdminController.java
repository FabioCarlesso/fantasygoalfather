package com.fantasygoalfather.conta;

import com.fantasygoalfather.conta.ContaDtos.UsuarioAdminDto;
import com.fantasygoalfather.conta.ContaDtos.UsuarioComLinkDto;
import com.fantasygoalfather.conta.ContaDtos.UsuarioRequest;
import com.fantasygoalfather.conta.GestaoUsuariosService.UsuarioComLink;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gestão dos participantes. Restrito a ADMIN pelo SecurityConfig ({@code /api/admin/**}). */
@RestController
@RequestMapping("/api/admin/usuarios")
@Tag(name = "Admin · Usuários")
public class UsuarioAdminController {

    private final GestaoUsuariosService gestao;
    private final LinksAcesso links;

    UsuarioAdminController(GestaoUsuariosService gestao, LinksAcesso links) {
        this.gestao = gestao;
        this.links = links;
    }

    @GetMapping
    @Operation(summary = "Lista os participantes por nome")
    public List<UsuarioAdminDto> listar() {
        return gestao.listar().stream().map(UsuarioAdminDto::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastra um participante e devolve o link de ativação (409 se usuário ou e-mail já existem)")
    public UsuarioComLinkDto criar(@Valid @RequestBody UsuarioRequest request, @AuthenticationPrincipal UsuarioLogado eu) {
        return comLink(gestao.criar(request.dados(), eu.id()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edita nome, usuário, e-mail e papel")
    public UsuarioAdminDto editar(
            @PathVariable Long id, @Valid @RequestBody UsuarioRequest request, @AuthenticationPrincipal UsuarioLogado eu) {
        return UsuarioAdminDto.de(gestao.editar(id, request.dados(), eu.id()));
    }

    @PostMapping("/{id}/desativar")
    @Operation(summary = "Desativa a conta (a sessão aberta cai na requisição seguinte)")
    public UsuarioAdminDto desativar(@PathVariable Long id, @AuthenticationPrincipal UsuarioLogado eu) {
        return UsuarioAdminDto.de(gestao.desativar(id, eu.id()));
    }

    @PostMapping("/{id}/reativar")
    @Operation(summary = "Reativa a conta e desfaz um bloqueio por tentativas")
    public UsuarioAdminDto reativar(@PathVariable Long id) {
        return UsuarioAdminDto.de(gestao.reativar(id));
    }

    @PostMapping("/{id}/link")
    @Operation(summary = "Gera um novo link de ativação ou troca de senha; os anteriores deixam de valer")
    public UsuarioComLinkDto novoLink(@PathVariable Long id, @AuthenticationPrincipal UsuarioLogado eu) {
        return comLink(gestao.novoLink(id, eu.id()));
    }

    private UsuarioComLinkDto comLink(UsuarioComLink resultado) {
        return new UsuarioComLinkDto(UsuarioAdminDto.de(resultado.usuario()), links.de(resultado.link()));
    }
}
