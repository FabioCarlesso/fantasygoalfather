package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.escalacao.EscalacaoDtos.EscalacaoDto;
import com.fantasygoalfather.escalacao.EscalacaoDtos.SalvarEscalacaoRequest;
import com.fantasygoalfather.escalacao.EscalacaoDtos.SalvarTimeRequest;
import com.fantasygoalfather.escalacao.EscalacaoDtos.TimeDto;
import com.fantasygoalfather.escalacao.TimeService.TimeSalvo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Time do participante e escalação da rodada. */
@RestController
@RequestMapping("/api/times")
@Tag(name = "Times", description = "Time do participante, patrimônio e escalação da rodada")
public class TimeController {

    private static final String DESC_TEMPORADA = "Ano da temporada; padrão: a temporada atual";

    private final TimeService times;
    private final EscalacaoService escalacoes;

    public TimeController(TimeService times, EscalacaoService escalacoes) {
        this.times = times;
        this.escalacoes = escalacoes;
    }

    @GetMapping("/meu")
    @Operation(summary = "Meu time, com o patrimônio atual (404 com codigo TIME_INEXISTENTE se ainda não criou)")
    public TimeDto meu(@AuthenticationPrincipal UsuarioLogado eu,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return times.meu(eu.id(), temporada);
    }

    @PutMapping("/meu")
    @Operation(summary = "Cria (201) ou edita (200) meu time: nome único e escudo (409 NOME_EM_USO)")
    public ResponseEntity<TimeDto> salvar(@AuthenticationPrincipal UsuarioLogado eu,
            @Valid @RequestBody SalvarTimeRequest request) {
        TimeSalvo salvo = times.salvar(eu.id(), request);
        return ResponseEntity.status(salvo.criado() ? HttpStatus.CREATED : HttpStatus.OK).body(salvo.time());
    }

    @GetMapping("/meu/escalacao")
    @Operation(summary = "Minha escalação na rodada atual, com patrimônio, custo, saldo e avisos")
    public EscalacaoDto minhaEscalacao(@AuthenticationPrincipal UsuarioLogado eu) {
        return escalacoes.minha(eu.id());
    }

    @PutMapping("/meu/escalacao")
    @Operation(summary = "Salva minha escalação na rodada atual",
            description = "422 com a lista erros [{codigo, vaga, atletaId, mensagem}] se alguma regra é violada; "
                    + "423 (MERCADO_FECHADO) depois do fechamento do mercado.")
    public EscalacaoDto salvarEscalacao(@AuthenticationPrincipal UsuarioLogado eu,
            @Valid @RequestBody SalvarEscalacaoRequest request) {
        return escalacoes.salvar(eu.id(), request);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Time pelo ID, com o patrimônio atual")
    public TimeDto buscar(@PathVariable Long id,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return times.buscar(id, temporada);
    }

    @GetMapping("/{id}/rodadas/{numero}")
    @Operation(summary = "Escalação de um time na rodada",
            description = "A do próprio usuário sempre; a de outros só depois do fechamento do mercado da rodada "
                    + "(403 ESCALACAO_OCULTA antes).")
    public EscalacaoDto daRodada(@AuthenticationPrincipal UsuarioLogado eu, @PathVariable Long id,
            @PathVariable int numero,
            @Parameter(description = DESC_TEMPORADA) @RequestParam(required = false) Integer temporada) {
        return escalacoes.daRodada(eu.id(), id, numero, temporada);
    }
}
