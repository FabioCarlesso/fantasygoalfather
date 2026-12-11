package com.fantasygoalfather.mercado;

import com.fantasygoalfather.admin.Auditoria;
import com.fantasygoalfather.catalogo.OrigemStatus;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.mercado.MercadoDtos.AtletaStatusDto;
import com.fantasygoalfather.mercado.MercadoDtos.AtualizarFaixaPrecoRequest;
import com.fantasygoalfather.mercado.MercadoDtos.AtualizarStatusRequest;
import com.fantasygoalfather.mercado.MercadoDtos.FaixaPrecoDto;
import com.fantasygoalfather.mercado.MercadoDtos.PrecosIniciaisDto;
import com.fantasygoalfather.mercado.MercadoDtos.StatusAtletaDto;
import com.fantasygoalfather.mercado.StatusAtletaService.ResumoContundidos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administração do mercado (protegido por {@code /api/admin/**} no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/mercado")
@Tag(name = "Admin · Mercado", description = "Preços iniciais, faixas por posição e status dos atletas")
public class MercadoAdminController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada atual";

    private final PrecosIniciaisService precos;
    private final StatusAtletaService status;

    public MercadoAdminController(PrecosIniciaisService precos, StatusAtletaService status) {
        this.precos = precos;
        this.status = status;
    }

    @PostMapping("/precos-iniciais")
    @Operation(summary = "Define os preços da rodada 1: preço final do Cartola 2026 para quem continua e a faixa "
            + "da posição para os novos. Idempotente; só com o mercado da rodada 1 aberto")
    public PrecosIniciaisDto definirPrecosIniciais(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return precos.definir(temporada);
    }

    @GetMapping("/faixas-preco-inicial")
    @Operation(summary = "Preço inicial dos atletas novos por posição")
    public List<FaixaPrecoDto> faixas(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return precos.faixas(temporada);
    }

    @PutMapping("/faixas-preco-inicial/{posicao}")
    @Operation(summary = "Altera o preço inicial dos atletas novos de uma posição (vale na próxima definição)")
    public FaixaPrecoDto definirFaixa(
            @PathVariable String posicao,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Valid @RequestBody AtualizarFaixaPrecoRequest req) {
        return precos.definirFaixa(temporada, posicao, req.preco());
    }

    @GetMapping("/atletas")
    @Operation(summary = "Atletas com o status e a origem dele, por apelido (paginado; o sort é ignorado)")
    public Page<AtletaStatusDto> atletas(@RequestParam(required = false) Long clube,
            @RequestParam(required = false) String posicao,
            @RequestParam(required = false) StatusAtleta status,
            @RequestParam(required = false) OrigemStatus origem,
            @Parameter(description = "Trecho do apelido ou do nome") @RequestParam(required = false) String busca,
            @ParameterObject @PageableDefault(size = 50) Pageable pageable) {
        return this.status.listar(clube, posicao, status, origem, busca, pageable);
    }

    @PutMapping("/atletas/{id}/status")
    @Operation(summary = "Define o status do atleta (origem MANUAL): prevalece sobre o automático até a abertura da "
            + "próxima rodada")
    public StatusAtletaDto definirStatus(@PathVariable Long id, @Valid @RequestBody AtualizarStatusRequest req) {
        Auditoria.detalhar("status " + req.status());
        return status.definirManual(id, req.status());
    }

    @DeleteMapping("/atletas/{id}/status")
    @Operation(summary = "Devolve o atleta ao status automático (suspenso, se cumpre suspensão; senão, provável)")
    public StatusAtletaDto voltarAoAutomatico(@PathVariable Long id) {
        return status.voltarAoAutomatico(id);
    }

    @PostMapping("/contundidos")
    @Operation(summary = "Atualiza os contundidos pela API-Football (/injuries, 1 requisição por rodada, com "
            + "cache): listados viram CONTUNDIDO, salvo status manual; quem saiu da lista volta a PROVAVEL")
    public ResumoContundidos atualizarContundidos(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Parameter(description = "Número da rodada; padrão: a atual") @RequestParam(required = false) Integer rodada) {
        return status.atualizarContundidos(temporada, rodada);
    }
}
