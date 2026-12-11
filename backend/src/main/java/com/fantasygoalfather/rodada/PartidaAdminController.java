package com.fantasygoalfather.rodada;

import com.fantasygoalfather.admin.Auditoria;
import com.fantasygoalfather.rodada.CicloDtos.ResumoCicloDto;
import com.fantasygoalfather.rodada.PartidaAdminDtos.PartidaAdminDto;
import com.fantasygoalfather.rodada.PartidaAdminDtos.ResultadoRequest;
import com.fantasygoalfather.rodada.PartidaAdminDtos.ScoutsRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Resultado e scouts manuais de uma partida (protegido por {@code /api/admin/**} no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/partidas/{id}")
@Tag(name = "Admin · Partidas", description = "Grade de scouts, placar e status lançados pelo ADMIN (plano B da API)")
class PartidaAdminController {

    private final PartidaAdminService partidas;
    private final CicloRodadaService ciclo;

    PartidaAdminController(PartidaAdminService partidas, CicloRodadaService ciclo) {
        this.partidas = partidas;
        this.ciclo = ciclo;
    }

    @GetMapping
    @Operation(summary = "Partida com a grade atletas × scouts")
    PartidaAdminDto detalhe(@PathVariable long id) {
        return partidas.detalhe(id);
    }

    @PutMapping("/resultado")
    @Operation(summary = "Define status e placar (origem manual): encerrar, adiar, cancelar. A sincronização deixa de "
            + "alterar a partida até o DELETE")
    PartidaAdminDto definirResultado(@PathVariable long id, @Valid @RequestBody ResultadoRequest req) {
        Auditoria.detalhar(req.status() + (req.placarCasa() == null ? ""
                : " " + req.placarCasa() + " x " + req.placarVisitante())
                + (req.dataHora() == null ? "" : ", em " + req.dataHora()));
        return partidas.definirResultado(id, req);
    }

    @DeleteMapping("/resultado")
    @Operation(summary = "Devolve status e placar ao automático (mudam na próxima sincronização)")
    PartidaAdminDto devolverResultado(@PathVariable long id) {
        return partidas.devolverResultado(id);
    }

    @PutMapping("/scouts")
    @Operation(summary = "Lança scouts, minutos e entrada em campo de vários atletas (origem MANUAL), tudo ou nada")
    PartidaAdminDto lancarScouts(@PathVariable long id, @Valid @RequestBody ScoutsRequest req) {
        Auditoria.detalhar("scouts de " + req.atletas().size() + " atletas: " + req.atletas().stream()
                .map(a -> a.atletaId() + "=" + (a.scouts() == null ? "{}" : a.scouts())).toList());
        return partidas.lancarScouts(id, req.atletas());
    }

    @PutMapping("/pronta")
    @Operation(summary = "Dá a partida como pronta só com os scouts manuais, sem esperar a API. 409 sem nenhum scout")
    PartidaAdminDto darComoPronta(@PathVariable long id) {
        return partidas.darComoPronta(id);
    }

    @DeleteMapping("/pronta")
    @Operation(summary = "Volta a usar os scouts da API (as correções manuais continuam prevalecendo)")
    PartidaAdminDto voltarAUsarApi(@PathVariable long id) {
        return partidas.voltarAUsarApi(id);
    }

    @PostMapping("/reprocessamento")
    @Operation(summary = "Reconverte os scouts da partida (do cache, sem requisições) e recalcula a rodada dela, com "
            + "as mesmas regras do reprocessamento da rodada")
    ResumoCicloDto reprocessar(@PathVariable long id) {
        return CicloRodadaAdminController.auditado(ciclo.reprocessarPartida(id));
    }
}
