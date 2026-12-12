package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Representações de times e escalações expostas pela API. */
public final class EscalacaoDtos {

    private EscalacaoDtos() {
    }

    /**
     * Time com o patrimônio atual na temporada (o da última rodada consolidada ou, antes da 1ª, as cartoletas
     * iniciais).
     */
    public record TimeDto(Long id, String nome, String escudo, Integer temporada, BigDecimal patrimonio) {
    }

    public record SalvarTimeRequest(
            @NotBlank @Size(min = 3, max = 40) String nome,
            @Size(max = 500) String escudo) {
    }

    /**
     * Escalação da rodada atual.
     *
     * @param esquema código do esquema (ex.: 4-3-3), como em {@code GET /api/regras}
     * @param atletas IDs dos 11 jogadores e do técnico
     * @param capitao ID do capitão (um dos jogadores, não o técnico)
     * @param reservas IDs dos reservas, até um por posição de jogador (opcional)
     * @param reservaLuxo ID do reserva de luxo, um dos reservas (opcional)
     */
    public record SalvarEscalacaoRequest(
            @NotBlank String esquema,
            @NotNull @Size(max = 30) List<@NotNull Long> atletas,
            Long capitao,
            @Size(max = 10) List<@NotNull Long> reservas,
            Long reservaLuxo) {

        public SalvarEscalacaoRequest(String esquema, List<Long> atletas, Long capitao) {
            this(esquema, atletas, capitao, null, null);
        }

        public SalvarEscalacaoRequest(String esquema, List<Long> atletas, Long capitao, List<Long> reservas) {
            this(esquema, atletas, capitao, reservas, null);
        }

        /** Reservas pedidos, sem nulo. */
        public List<Long> reservasOuVazio() {
            return reservas == null ? List.of() : reservas;
        }
    }

    /**
     * Violação de uma regra da escalação (ou aviso). {@code vaga} é o código da posição afetada e
     * {@code atletaId} o atleta, quando a regra se aplica a um deles.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ErroEscalacao(RegraEscalacao codigo, String vaga, Long atletaId, String mensagem) {
    }

    /** Time resumido dentro da escalação. */
    public record TimeResumoDto(Long id, String nome, String escudo) {

        static TimeResumoDto de(Time time) {
            return new TimeResumoDto(time.getId(), time.getNome(), time.getEscudo());
        }
    }

    /**
     * Escalação de um time numa rodada. Sem escalação, {@code esquema} e {@code capitaoId} vêm nulos e
     * {@code atletas} vazio.
     *
     * @param patrimonio patrimônio do time antes da rodada (o limite de custo da escalação)
     * @param custo Σ dos preços de compra
     * @param saldo patrimônio − custo
     * @param pontos pontos do time na rodada, depois da consolidação (nulo antes)
     * @param avisos atletas indisponíveis escalados (não impedem salvar)
     * @param reservas reservas por posição, fora do custo; {@code substituiu} preenchido depois da consolidação
     * @param creditos créditos de patrimônio (#64) que passam a valer nesta rodada, já somados ao patrimônio
     */
    public record EscalacaoDto(Integer temporada, Integer rodada, StatusRodada statusRodada, boolean mercadoAberto,
            TimeResumoDto time, String esquema, Long capitaoId, boolean copiada, OffsetDateTime atualizadaEm,
            BigDecimal patrimonio, BigDecimal custo, BigDecimal saldo, BigDecimal pontos,
            List<AtletaEscaladoDto> atletas, List<ErroEscalacao> avisos, List<ReservaDto> reservas,
            List<CreditoDtos.CreditoRodadaDto> creditos) {
    }

    /**
     * Reserva escalado.
     *
     * @param preco preço no mercado da rodada (nulo se não tem)
     * @param substituiu titular em cujo lugar entrou, depois da consolidação (nulo: não entrou)
     * @param luxo reserva de luxo (#33)
     */
    public record ReservaDto(Long id, String apelido, String posicao, ClubeDto clube, StatusAtleta status,
            String fotoUrl, BigDecimal preco, BigDecimal pontos, Long substituiu, boolean luxo) {
    }

    /** Atleta escalado: preço pago e, depois da consolidação, os pontos na rodada. */
    public record AtletaEscaladoDto(Long id, String apelido, String posicao, ClubeDto clube, StatusAtleta status,
            String fotoUrl, BigDecimal precoCompra, BigDecimal pontos, boolean capitao) {
    }
}
