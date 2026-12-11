package com.fantasygoalfather.mercado;

import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.OrigemStatus;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusRodada;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Representações do mercado expostas pela API. */
public final class MercadoDtos {

    private MercadoDtos() {
    }

    /**
     * Atleta no mercado da rodada (card do mercado: foto, apelido, status, clube, posição, adversário, preço,
     * variação, média e última pontuação).
     *
     * @param ultimaPontuacao pontos na rodada anterior (nulo se não jogou ou ainda não houve rodada)
     * @param confronto partida do clube na rodada (nulo se o clube não joga nela)
     */
    public record AtletaMercadoDto(Long id, String nome, String apelido, String fotoUrl, String posicao,
            ClubeDto clube, StatusAtleta status, OrigemStatus statusOrigem, BigDecimal preco, BigDecimal variacao,
            BigDecimal media, Integer jogos, BigDecimal ultimaPontuacao, ConfrontoDto confronto) {
    }

    /** Partida do clube do atleta na rodada. */
    public record ConfrontoDto(ClubeDto adversario, boolean mandante, OffsetDateTime dataHora) {
    }

    /**
     * Estado do mercado.
     *
     * @param aberto se dá para escalar agora: rodada ABERTO e antes do fechamento
     * @param fechamentoMercado horário de fechamento: o da rodada ou, sem ele, o 1º jogo válido menos
     *     {@code minutos_fechamento_mercado}; nulo se a rodada ainda não tem jogo com data
     * @param fechamentoCalculado se o fechamento foi calculado a partir dos jogos (a rodada não tinha um)
     * @param agora relógio do servidor, para a contagem regressiva no front
     */
    public record StatusMercadoDto(Integer temporada, Integer rodada, StatusRodada status, boolean aberto,
            OffsetDateTime fechamentoMercado, boolean fechamentoCalculado, OffsetDateTime agora) {
    }

    /** Preço inicial dos atletas novos de uma posição. */
    public record FaixaPrecoDto(String posicao, BigDecimal preco) {
    }

    public record AtualizarFaixaPrecoRequest(
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 4, fraction = 2) BigDecimal preco) {
    }

    /**
     * Resultado da definição dos preços iniciais.
     *
     * @param atletas atletas com clube que receberam preço na rodada 1
     * @param doCartola preço, média e jogos do Cartola 2026
     * @param pelaFaixa atletas novos, com o preço da faixa da posição
     * @param timeMediano custo de um time de atletas de preço mediano em cada esquema
     */
    public record PrecosIniciaisDto(Integer temporada, Integer rodada, int atletas, int doCartola, int pelaFaixa,
            BigDecimal cartoletasIniciais, List<CustoEsquemaDto> timeMediano) {
    }

    /**
     * Custo de 11 atletas + técnico com o preço mediano de cada posição. {@code cabeNasCartoletas} é nulo
     * quando a temporada não tem configuração do jogo (sem cartoletas iniciais para comparar).
     */
    public record CustoEsquemaDto(String esquema, BigDecimal custo, Boolean cabeNasCartoletas) {
    }

    public record AtualizarStatusRequest(@NotNull StatusAtleta status) {
    }

    /** Atleta na tela de status do ADMIN. */
    public record AtletaStatusDto(Long id, String nome, String apelido, String posicao, ClubeDto clube,
            StatusAtleta status, OrigemStatus statusOrigem) {
    }

    public record StatusAtletaDto(Long id, String apelido, StatusAtleta status, OrigemStatus statusOrigem) {
    }
}
