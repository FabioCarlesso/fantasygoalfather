package com.fantasygoalfather.catalogo;

import com.fantasygoalfather.catalogo.CatalogoDtos.AtletaDto;
import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.CatalogoDtos.PartidaDto;
import com.fantasygoalfather.catalogo.CatalogoDtos.RodadaDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** APIs de leitura do catálogo: rodadas, clubes, partidas e atletas. */
@RestController
@RequestMapping("/api")
@Tag(name = "Catálogo", description = "Temporada, rodadas, clubes, partidas e atletas")
public class CatalogoController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada atual";

    private final CatalogoService catalogo;

    public CatalogoController(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping("/rodadas")
    @Operation(summary = "Lista as rodadas da temporada")
    public Page<RodadaDto> rodadas(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @ParameterObject @PageableDefault(size = 38, sort = "numero") Pageable pageable) {
        return catalogo.listarRodadas(temporada, pageable);
    }

    @GetMapping("/rodadas/atual")
    @Operation(summary = "Rodada atual: a primeira ainda não consolidada (ou a última, no fim da temporada)")
    public RodadaDto rodadaAtual(
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return catalogo.rodadaAtual(temporada);
    }

    @GetMapping("/rodadas/{numero}/partidas")
    @Operation(summary = "Lista as partidas de uma rodada")
    public Page<PartidaDto> partidas(
            @PathVariable int numero,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @ParameterObject @PageableDefault(size = 20, sort = "dataHora") Pageable pageable) {
        return catalogo.partidasDaRodada(temporada, numero, pageable);
    }

    @GetMapping("/clubes")
    @Operation(summary = "Lista os clubes")
    public Page<ClubeDto> clubes(@ParameterObject @PageableDefault(size = 20, sort = "nome") Pageable pageable) {
        return catalogo.listarClubes(pageable);
    }

    @GetMapping("/atletas")
    @Operation(summary = "Lista atletas, com filtros opcionais por clube, posição e status")
    public Page<AtletaDto> atletas(
            @Parameter(description = "ID do clube") @RequestParam(required = false) Long clube,
            @Parameter(description = "Código da posição: GOL, LAT, ZAG, MEI, ATA ou TEC")
            @RequestParam(required = false) String posicao,
            @Parameter(description = "Status do atleta") @RequestParam(required = false) StatusAtleta status,
            @ParameterObject @PageableDefault(size = 20, sort = "apelido", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return catalogo.listarAtletas(clube, posicao, status, pageable);
    }
}
