package com.fantasygoalfather.liga;

import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.liga.LigaDtos.ConviteDto;
import com.fantasygoalfather.liga.LigaDtos.DestaquesDto;
import com.fantasygoalfather.liga.LigaDtos.LigaDto;
import com.fantasygoalfather.liga.LigaDtos.MataMataDto;
import com.fantasygoalfather.liga.LigaDtos.RankingDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Ligas do participante: classificação, destaques e entrada por convite. */
@RestController
@RequestMapping("/api/ligas")
@Tag(name = "Ligas", description = "Classificação, destaques da rodada e entrada pelo link de convite")
public class LigaController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada atual";
    private static final String DESC_RODADA = "Número da rodada; padrão: a última consolidada";

    private final LigaService ligas;
    private final RankingService rankings;
    private final MataMataService mataMata;

    LigaController(LigaService ligas, RankingService rankings, MataMataService mataMata) {
        this.ligas = ligas;
        this.rankings = rankings;
        this.mataMata = mataMata;
    }

    @GetMapping
    @Operation(summary = "Minhas ligas, a principal primeiro")
    public List<LigaDto> minhas(@AuthenticationPrincipal UsuarioLogado eu) {
        return ligas.minhas(eu.id());
    }

    @GetMapping("/{id}/ranking")
    @Operation(summary = "Classificação geral e da rodada",
            description = "Só contam as rodadas consolidadas. 404 se a rodada pedida ainda não foi consolidada.")
    public RankingDto ranking(@AuthenticationPrincipal UsuarioLogado eu, @PathVariable Long id,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Parameter(description = DESC_RODADA) @RequestParam(required = false) Integer rodada) {
        return rankings.ranking(id, eu, temporada, rodada);
    }

    @GetMapping("/{id}/destaques")
    @Operation(summary = "Mito, maior pontuador e mais escalados da rodada",
            description = "Com o mercado da rodada aberto vem tudo vazio: a escalação dos outros é secreta até o "
                    + "fechamento.")
    public DestaquesDto destaques(@AuthenticationPrincipal UsuarioLogado eu, @PathVariable Long id,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada,
            @Parameter(description = DESC_RODADA) @RequestParam(required = false) Integer rodada) {
        return rankings.destaques(id, eu, temporada, rodada);
    }

    @GetMapping("/{id}/mata-mata")
    @Operation(summary = "Chave do mata-mata",
            description = "Antes do sorteio, os inscritos; depois, as fases com os confrontos. Só contam as rodadas "
                    + "consolidadas. 404 se a liga não for um mata-mata.")
    public MataMataDto chave(@AuthenticationPrincipal UsuarioLogado eu, @PathVariable Long id) {
        return mataMata.chave(id, eu);
    }

    @GetMapping("/convites/{token}")
    @Operation(summary = "Liga de um link de convite (404 se ele não vale mais)")
    public ConviteDto convite(@AuthenticationPrincipal UsuarioLogado eu, @PathVariable String token) {
        return ligas.convite(token, eu.id());
    }

    @PostMapping("/convites/{token}/entrar")
    @Operation(summary = "Entra na liga pelo link de convite (404 se ele não vale mais)")
    public LigaDto entrar(@AuthenticationPrincipal UsuarioLogado eu, @PathVariable String token) {
        return ligas.entrar(token, eu.id());
    }
}
