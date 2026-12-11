package com.fantasygoalfather.liga;

import com.fantasygoalfather.catalogo.StatusRodada;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Representações das ligas na API. */
public final class LigaDtos {

    private LigaDtos() {
    }

    /** @param membros quantos participantes a liga tem */
    public record LigaDto(Long id, String nome, TipoLiga tipo, List<CriterioDesempate> desempate, int membros) {
    }

    /** Liga no painel do ADMIN, com a situação do link de convite (o link em si só aparece ao ser gerado). */
    public record LigaAdminDto(Long id, String nome, TipoLiga tipo, List<CriterioDesempate> desempate, int membros,
            boolean conviteAtivo, OffsetDateTime conviteCriadoEm) {
    }

    /** @param desempate nulo: o padrão (maior pontuação em uma rodada e depois patrimônio) */
    public record SalvarLigaRequest(@NotBlank @Size(max = 60) String nome, List<@NotNull CriterioDesempate> desempate) {
    }

    public record AdicionarMembroRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Long usuarioId) {
    }

    public record MembroDto(Long usuarioId, String nome, Long timeId, String time, OffsetDateTime entrouEm) {
    }

    public record ConviteLinkDto(String url) {
    }

    /** Liga para a qual um link de convite aponta. */
    public record ConviteDto(Long ligaId, String nome, int membros, boolean jaSouMembro) {
    }

    /**
     * Classificação da liga depois de uma rodada consolidada.
     *
     * @param rodada rodada de referência; nula se nenhuma foi consolidada (todos com 0 ponto)
     * @param rodadas rodadas consolidadas da temporada, em ordem
     * @param linhas membros, na ordem do geral
     */
    public record RankingDto(LigaDto liga, Integer temporada, Integer rodada, List<Integer> rodadas,
            List<LinhaRankingDto> linhas) {
    }

    /**
     * Membro na classificação.
     *
     * @param timeId nulo se ele ainda não criou o time
     * @param eu é o usuário logado
     * @param escalou tem escalação na rodada de referência
     * @param variacaoGeral posições ganhas (positivo) ou perdidas desde a rodada anterior; nulo na 1ª
     * @param patrimonio depois da rodada; nulo sem time
     */
    public record LinhaRankingDto(Long usuarioId, String participante, Long timeId, String time, boolean eu,
            boolean escalou, int posicaoGeral, Integer variacaoGeral, BigDecimal pontosGeral, int posicaoRodada,
            Integer variacaoRodada, BigDecimal pontosRodada, BigDecimal maiorPontuacao, BigDecimal patrimonio) {
    }

    /**
     * Destaques de uma rodada. Mito e maior pontuador só com a rodada consolidada; mais escalados só com o mercado
     * dela fechado (até lá a escalação dos outros é secreta).
     */
    public record DestaquesDto(Integer temporada, Integer rodada, StatusRodada status, MitoDto mito,
            AtletaPontosDto maiorPontuador, int timesEscalados, List<MaisEscaladoDto> maisEscalados) {
    }

    /** Time da liga com a maior pontuação da rodada. */
    public record MitoDto(Long usuarioId, String participante, Long timeId, String time, BigDecimal pontos) {
    }

    public record AtletaPontosDto(Long atletaId, String apelido, String posicao, String clube, BigDecimal pontos) {
    }

    /** @param times quantos times da liga escalaram o atleta */
    public record MaisEscaladoDto(Long atletaId, String apelido, String posicao, String clube, int times) {
    }
}
