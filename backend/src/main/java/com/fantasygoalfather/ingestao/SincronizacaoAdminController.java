package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.ingestao.SincronizacaoService.Resumo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sincronização com a API-Football sob demanda. Restrito a ADMIN pelo SecurityConfig ({@code /api/admin/**}). */
@RestController
@RequestMapping("/api/admin/sincronizacao")
@Tag(name = "Admin · Sincronização", description = "Clubes, elencos e tabela via API-Football")
public class SincronizacaoAdminController {

    /** Estado da sincronização e da cota do dia. {@code ultima} é nula se ainda não rodou desde a subida. */
    public record SincronizacaoDto(boolean emAndamento, Resumo ultima, CotaDto cota) {
    }

    /** Consumo da API-Football hoje (dia UTC). */
    public record CotaDto(int consumoHoje, int limiteDiario, int reserva) {
    }

    private final SincronizacaoService sincronizacao;
    private final QuotaGuard quota;

    SincronizacaoAdminController(SincronizacaoService sincronizacao, QuotaGuard quota) {
        this.sincronizacao = sincronizacao;
        this.quota = quota;
    }

    @GetMapping
    @Operation(summary = "Situação da sincronização: em andamento, resultado da última execução e cota do dia")
    public SincronizacaoDto situacao() {
        return new SincronizacaoDto(sincronizacao.emAndamento(), sincronizacao.ultimo().orElse(null),
                new CotaDto(quota.consumoHoje(), quota.limiteDiario(), quota.reserva()));
    }

    @PostMapping
    @Operation(summary = "Inicia a sincronização em segundo plano (202); 409 se já há uma em andamento. "
            + "Acompanhe pelo GET")
    public ResponseEntity<SincronizacaoDto> sincronizar() {
        if (sincronizacao.emAndamento()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(situacao());
        }
        // Pode levar minutos na primeira vez (7 s entre chamadas no plano grátis): roda fora da requisição.
        Thread.ofVirtual().name("sincronizacao-admin").start(sincronizacao::sincronizar);
        return ResponseEntity.accepted().body(situacao());
    }
}
