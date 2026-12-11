package com.fantasygoalfather.ingestao.scouts;

import com.fantasygoalfather.admin.Auditoria;
import com.fantasygoalfather.ingestao.QuotaGuard;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResultadoPartida;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.ResumoLote;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService.Situacao;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ingestão de scouts sob demanda e correção manual. Restrito a ADMIN pelo SecurityConfig
 * ({@code /api/admin/**}). {@code temporada} omitida = {@code app.api-football.temporada}.
 */
@RestController
@RequestMapping("/api/admin/scouts")
@Tag(name = "Admin · Scouts", description = "Ingestão de scouts da API-Football, reprocessamento e correção manual")
public class ScoutsAdminController {

    /** Estado da ingestão e da cota do dia. {@code ultimoLote} é nulo se nenhum lote rodou desde a subida. */
    public record SituacaoDto(boolean emAndamento, ResumoLote ultimoLote, int consumoHoje, int limiteDiario,
            int reserva) {
    }

    /**
     * Correção manual: códigos informados passam a ser MANUAL (0 zera o valor da API). {@code entrouEmCampo}
     * e {@code minutos} são opcionais.
     */
    public record CorrecaoManualRequest(Map<String, Integer> scouts, Boolean entrouEmCampo, Integer minutos) {
    }

    private final IngestaoScoutsService ingestao;
    private final ScoutsRepositorio repositorio;
    private final QuotaGuard quota;

    ScoutsAdminController(IngestaoScoutsService ingestao, ScoutsRepositorio repositorio, QuotaGuard quota) {
        this.ingestao = ingestao;
        this.repositorio = repositorio;
        this.quota = quota;
    }

    @GetMapping
    @Operation(summary = "Situação: ingestão em andamento, último lote (rodada, reprocessamento ou backfill) e cota")
    public SituacaoDto situacao() {
        return new SituacaoDto(ingestao.emAndamento(), ingestao.ultimoLote().orElse(null), quota.consumoHoje(),
                quota.limiteDiario(), quota.reserva());
    }

    @PostMapping("/partidas/{partidaId}/ingestao")
    @Operation(summary = "Ingere os scouts de uma partida (no máximo 2 buscas por partida encerrada; depois só o "
            + "cache). 409 se outra ingestão está em andamento")
    public ResponseEntity<ResultadoPartida> ingerirPartida(@PathVariable long partidaId) {
        ResultadoPartida resultado = ingestao.ingerirPartida(partidaId);
        Auditoria.detalhar(String.valueOf(resultado.situacao()));
        return ResponseEntity.status(resultado.situacao() == Situacao.IGNORADA ? HttpStatus.CONFLICT : HttpStatus.OK)
                .body(resultado);
    }

    @PostMapping("/rodadas/{rodada}/ingestao")
    @Operation(summary = "Ingere os scouts de todas as partidas da rodada em segundo plano (202); 409 se outra "
            + "ingestão está em andamento. Acompanhe pelo GET /api/admin/scouts")
    public ResponseEntity<SituacaoDto> ingerirRodada(@PathVariable int rodada,
            @RequestParam(required = false) Integer temporada) {
        if (ingestao.emAndamento()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(situacao());
        }
        int ano = temporada == null ? ingestao.temporadaPadrao() : temporada;
        // Até ~2 requisições por partida com 7 s entre elas: roda fora da requisição.
        Thread.ofVirtual().name("scouts-rodada-" + rodada).start(() -> ingestao.ingerirRodada(ano, rodada));
        return ResponseEntity.accepted().body(situacao());
    }

    @PostMapping("/rodadas/{rodada}/reprocessamento")
    @Operation(summary = "Reconverte os scouts da rodada a partir do cache bruto, sem nenhuma requisição à API")
    public ResponseEntity<ResumoLote> reprocessarRodada(@PathVariable int rodada,
            @RequestParam(required = false) Integer temporada) {
        ResumoLote resumo = ingestao.reprocessarRodada(temporada == null ? ingestao.temporadaPadrao() : temporada,
                rodada);
        Auditoria.detalhar(String.valueOf(resumo.situacao()));
        return ResponseEntity.status(resumo.situacao() == Situacao.IGNORADA ? HttpStatus.CONFLICT : HttpStatus.OK)
                .body(resumo);
    }

    @GetMapping("/partidas/{partidaId}")
    @Operation(summary = "Scouts gravados da partida, por atleta, com os códigos corrigidos manualmente")
    public List<ScoutsNaPartida> scoutsDaPartida(@PathVariable long partidaId) {
        return repositorio.daPartida(partidaId);
    }

    @PutMapping("/partidas/{partidaId}/atletas/{atletaId}")
    @Operation(summary = "Corrige scouts de um atleta na partida (origem MANUAL, nunca sobrescrita pela API)")
    public List<ScoutsNaPartida> corrigir(@PathVariable long partidaId, @PathVariable long atletaId,
            @RequestBody CorrecaoManualRequest correcao) {
        Auditoria.detalhar("scouts " + correcao.scouts());
        return ingestao.corrigirManual(partidaId, atletaId, correcao.scouts(), correcao.entrouEmCampo(),
                correcao.minutos());
    }
}
