package com.fantasygoalfather.escalacao;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Créditos de patrimônio (#64): o mesmo valor para todos os times da temporada. */
public final class CreditoDtos {

    private CreditoDtos() {
    }

    /** Pedido de crédito: valor positivo com 2 casas e o motivo que os participantes vão ver. */
    public record CriarCreditoRequest(
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 6, fraction = 2) BigDecimal valor,
            @NotBlank @Size(max = 200) String motivo) {
    }

    /** Situação do crédito: valendo (dá para estornar), estornado ou já gravado na consolidação da rodada. */
    public enum SituacaoCredito {
        VALE, ESTORNADO, CONSOLIDADO
    }

    /**
     * Crédito dado pelo ADMIN.
     *
     * @param rodada primeira rodada em que o crédito vale
     * @param criadoPor nome de quem deu (nulo se a conta foi apagada)
     * @param estornavel ainda dá para estornar: valendo e com a rodada antes da apuração
     */
    public record CreditoDto(Long id, BigDecimal valor, String motivo, int rodada, String criadoPor,
            OffsetDateTime criadoEm, OffsetDateTime estornadoEm, SituacaoCredito situacao, boolean estornavel) {
    }

    /**
     * Créditos da temporada e o que um crédito novo faria agora, para a prévia.
     *
     * @param rodadaDoNovo rodada em que um crédito dado agora passaria a valer: a atual com o mercado aberto, a
     *     seguinte com ele fechado; nulo com a temporada encerrada (não aceita crédito)
     * @param times quantos times recebem um crédito novo (todos)
     */
    public record CreditosDto(int temporada, Integer rodadaDoNovo, long times, List<CreditoDto> creditos) {
    }

    /** Crédito que passa a valer numa rodada, para o aviso na escalação. */
    public record CreditoRodadaDto(BigDecimal valor, String motivo) {
    }
}
