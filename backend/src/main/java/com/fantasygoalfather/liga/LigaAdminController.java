package com.fantasygoalfather.liga;

import com.fantasygoalfather.conta.LinksAcesso;
import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.liga.LigaDtos.AdicionarMembroRequest;
import com.fantasygoalfather.liga.LigaDtos.ConviteLinkDto;
import com.fantasygoalfather.liga.LigaDtos.LigaAdminDto;
import com.fantasygoalfather.liga.LigaDtos.MataMataDto;
import com.fantasygoalfather.liga.LigaDtos.MembroDto;
import com.fantasygoalfather.liga.LigaDtos.SalvarLigaRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gestão das ligas. Restrito a ADMIN pelo SecurityConfig ({@code /api/admin/**}). */
@RestController
@RequestMapping("/api/admin/ligas")
@Tag(name = "Admin · Ligas")
public class LigaAdminController {

    /** Tela do front que recebe o token do convite. */
    private static final String TELA_CONVITE = "/liga/convite/";

    private final LigaService ligas;
    private final MataMataService mataMata;
    private final LinksAcesso links;

    LigaAdminController(LigaService ligas, MataMataService mataMata, LinksAcesso links) {
        this.ligas = ligas;
        this.mataMata = mataMata;
        this.links = links;
    }

    @GetMapping
    @Operation(summary = "Todas as ligas")
    public List<LigaAdminDto> listar() {
        return ligas.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cria uma liga",
            description = "Pontos corridos: quem cria já entra nela. Mata-mata (tipo MATA_MATA): informe vagas (4, 8, 16"
                    + " ou 32) e rodada inicial; as vagas são de quem aceitar o convite primeiro.")
    public LigaAdminDto criar(@Valid @RequestBody SalvarLigaRequest request,
            @AuthenticationPrincipal UsuarioLogado eu) {
        return ligas.criar(request, eu.id());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edita o nome e as opções",
            description = "No mata-mata, depois do sorteio só o nome muda (409 para as opções).")
    public LigaAdminDto editar(@PathVariable Long id, @Valid @RequestBody SalvarLigaRequest request) {
        return ligas.editar(id, request);
    }

    @PostMapping("/{id}/mata-mata/sorteio")
    @Operation(summary = "Sorteia a chave do mata-mata",
            description = "Só com todas as vagas preenchidas, uma única vez e antes de o mercado da rodada inicial "
                    + "fechar (409). Depois dele, membros e opções ficam travados.")
    public MataMataDto sortear(@PathVariable Long id, @AuthenticationPrincipal UsuarioLogado eu) {
        return mataMata.sortear(id, eu);
    }

    @PostMapping("/{id}/convite")
    @Operation(summary = "Gera o link de convite, de uso compartilhado; o anterior deixa de valer")
    public ConviteLinkDto gerarConvite(@PathVariable Long id) {
        return new ConviteLinkDto(links.urlDoFront(TELA_CONVITE + ligas.gerarConvite(id)));
    }

    @DeleteMapping("/{id}/convite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoga o link de convite")
    public void revogarConvite(@PathVariable Long id) {
        ligas.revogarConvite(id);
    }

    @GetMapping("/{id}/membros")
    @Operation(summary = "Membros da liga, por nome")
    public List<MembroDto> membros(@PathVariable Long id) {
        return ligas.membros(id);
    }

    @PostMapping("/{id}/membros")
    @Operation(summary = "Inclui um participante na liga")
    public List<MembroDto> adicionar(@PathVariable Long id, @Valid @RequestBody AdicionarMembroRequest request) {
        return ligas.adicionar(id, request.usuarioId());
    }

    @DeleteMapping("/{id}/membros/{usuarioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Tira um participante da liga (o time e os pontos dele continuam)",
            description = "No mata-mata, depois do sorteio ninguém sai (409).")
    public void remover(@PathVariable Long id, @PathVariable Long usuarioId) {
        ligas.remover(id, usuarioId);
    }
}
