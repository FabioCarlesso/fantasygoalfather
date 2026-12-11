package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.StatusRodada;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Representações do ciclo da rodada na API. */
public final class CicloDtos {

    private CicloDtos() {
    }

    /**
     * Estado do ciclo de uma rodada.
     *
     * @param mercadoAberto status ABERTO e antes do fechamento
     * @param fechamentoCalculado o fechamento não está gravado na rodada: é o calculado pelo 1º jogo válido
     * @param partidas contagem das partidas por situação
     * @param pontuacoes atletas com pontos (parciais ou finais) na rodada
     * @param transicoesPermitidas destinos que o ADMIN pode forçar (só na rodada atual)
     * @param detalhes partidas com a situação de cada uma (só na consulta do ADMIN)
     * @param pendencias o que ainda impede a consolidação (só na consulta do ADMIN)
     * @param podeReprocessar se o ADMIN pode reprocessar a rodada agora (só na consulta do ADMIN)
     */
    public record CicloDto(int temporada, int rodada, StatusRodada status, boolean atual, boolean mercadoAberto,
            Instant fechamentoMercado, boolean fechamentoCalculado, Instant agora, MarcosDto marcos,
            ResumoPartidasDto partidas, int pontuacoes, Set<StatusRodada> transicoesPermitidas,
            List<PartidaCicloDto> detalhes, List<String> pendencias, Boolean podeReprocessar) {
    }

    /** Horários de cada passo do ciclo; nulos enquanto o passo não aconteceu. */
    public record MarcosDto(Instant abertaEm, Instant fechadaEm, Instant apuracaoIniciadaEm, Instant ultimaApuracaoEm,
            Instant consolidadaEm) {
    }

    public record ResumoPartidasDto(int total, int encerradas, int prontas, int foraDaJanela) {
    }

    /**
     * Partida da rodada no ciclo.
     *
     * @param casa abreviação do mandante
     * @param situacao PRONTA, FORA_DA_JANELA, NAO_ENCERRADA ou AGUARDANDO_SCOUTS
     * @param resultadoManual status e placar definidos pelo ADMIN
     * @param scoutsManuais dada como pronta pelo ADMIN só com dados manuais
     */
    public record PartidaCicloDto(long id, Instant dataHora, StatusPartida status, String casa, String visitante,
            Integer placarCasa, Integer placarVisitante, String situacao, int atletasComScouts,
            boolean buscaDefinitiva, boolean resultadoManual, boolean scoutsManuais) {
    }

    /**
     * Resultado de uma execução do ciclo (job ou ADMIN).
     *
     * @param situacao {@code EXECUTADO}; {@code IGNORADO} se outra execução do ciclo segurava a trava;
     *        {@code SEM_RODADA} se a temporada não tem rodadas
     * @param acoes o que foi feito, na ordem
     * @param pendencias o que ainda impede a consolidação da rodada em apuração
     */
    public record ResumoCicloDto(String situacao, Integer temporada, Integer rodada, StatusRodada status,
            List<String> acoes, List<String> pendencias) {
    }

    /**
     * Transição forçada pelo ADMIN.
     *
     * @param status novo status
     * @param fechamentoMercado só ao reabrir (FECHADO → ABERTO): novo horário de fechamento, no futuro. Omitido:
     *        o calculado pelo 1º jogo válido, que também precisa estar no futuro
     */
    public record TransicaoRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull StatusRodada status,
            Instant fechamentoMercado) {
    }
}
