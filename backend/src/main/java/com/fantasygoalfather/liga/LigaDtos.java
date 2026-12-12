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

    /**
     * @param membros quantos participantes a liga tem
     * @param mataMata opções do mata-mata (#29); nulo na liga de pontos corridos
     * @param premiacaoMensal pontos corridos: mostra o ranking de cada mês (#28)
     */
    public record LigaDto(Long id, String nome, TipoLiga tipo, List<CriterioDesempate> desempate, int membros,
            OpcoesMataMataDto mataMata, boolean premiacaoMensal) {
    }

    /** Liga no painel do ADMIN, com a situação do link de convite (o link em si só aparece ao ser gerado). */
    public record LigaAdminDto(Long id, String nome, TipoLiga tipo, List<CriterioDesempate> desempate, int membros,
            OpcoesMataMataDto mataMata, boolean premiacaoMensal, boolean conviteAtivo,
            OffsetDateTime conviteCriadoEm) {
    }

    /**
     * Opções do mata-mata.
     *
     * @param sorteado a chave já foi sorteada: membros e opções ficam travados
     */
    public record OpcoesMataMataDto(int vagas, int rodadaInicial, Chaveamento chaveamento,
            List<CriterioMataMata> desempate, boolean sorteado) {
    }

    /**
     * Cria ou edita uma liga. Os campos do mata-mata só valem com {@code tipo = MATA_MATA}; ao editar, o tipo não muda.
     *
     * @param desempate nulo: o padrão (maior pontuação em uma rodada e depois patrimônio)
     * @param tipo nulo: pontos corridos
     * @param vagas mata-mata: 4, 8, 16 ou 32
     * @param rodadaInicial mata-mata: rodada da 1ª fase
     * @param chaveamento mata-mata: nulo, aleatório
     * @param desempateMataMata mata-mata: nulo, pontos na temporada e depois patrimônio
     * @param premiacaoMensal pontos corridos: liga o ranking de cada mês; nulo mantém (ao criar, desligada)
     */
    public record SalvarLigaRequest(@NotBlank @Size(max = 60) String nome, List<@NotNull CriterioDesempate> desempate,
            TipoLiga tipo, Integer vagas, Integer rodadaInicial, Chaveamento chaveamento,
            List<@NotNull CriterioMataMata> desempateMataMata, Boolean premiacaoMensal) {

        /** Liga de pontos corridos. */
        public SalvarLigaRequest(String nome, List<CriterioDesempate> desempate) {
            this(nome, desempate, null, null, null, null, null, null);
        }
    }

    public record AdicionarMembroRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Long usuarioId) {
    }

    public record MembroDto(Long usuarioId, String nome, Long timeId, String time, OffsetDateTime entrouEm) {
    }

    public record ConviteLinkDto(String url) {
    }

    /**
     * Liga para a qual um link de convite aponta.
     *
     * @param vagas mata-mata: limite de membros (entra quem aceitar primeiro); nulo sem limite
     */
    public record ConviteDto(Long ligaId, String nome, TipoLiga tipo, int membros, Integer vagas,
            boolean jaSouMembro) {
    }

    /**
     * Chave do mata-mata.
     *
     * @param inscritos antes do sorteio: quem já entrou, por ordem de entrada
     * @param fases depois do sorteio: da primeira à final
     * @param campeao nulo até a final ser decidida
     */
    public record MataMataDto(LigaDto liga, Integer temporada, boolean sorteado, List<InscritoDto> inscritos,
            List<FaseDto> fases, LadoDto campeao) {
    }

    public record InscritoDto(Long usuarioId, String participante, String time, boolean eu) {
    }

    /** @param status da rodada; nulo se ela ainda não existe no calendário */
    public record FaseDto(int numero, int rodada, StatusRodada status, List<ConfrontoDto> confrontos) {
    }

    /**
     * Confronto. Lado nulo: depende do vencedor da fase anterior.
     *
     * @param vencedor usuário que passou; nulo até a rodada ser consolidada
     * @param criterio o critério de desempate que decidiu, com {@code motivo = DESEMPATE}
     */
    public record ConfrontoDto(int numero, LadoDto a, LadoDto b, Long vencedor, CalculadoraMataMata.Motivo motivo,
            CriterioMataMata criterio) {
    }

    /**
     * @param pontos na rodada da fase; nulo até ela ser consolidada
     * @param escalou tem escalação na rodada (só informado depois de consolidada)
     */
    public record LadoDto(Long usuarioId, String participante, Long timeId, String time, int semente,
            BigDecimal pontos, boolean escalou, boolean eu) {
    }

    /**
     * Classificação da liga depois de uma rodada consolidada.
     *
     * @param rodada rodada de referência; nula se nenhuma foi consolidada (todos com 0 ponto)
     * @param rodadas rodadas consolidadas da temporada (ou do período), em ordem
     * @param linhas membros, na ordem do geral (ou do período)
     * @param periodo turno ou mês pedido (#28): o "geral" soma só as rodadas dele; nulo, a temporada toda
     */
    public record RankingDto(LigaDto liga, Integer temporada, Integer rodada, List<Integer> rodadas,
            List<LinhaRankingDto> linhas, PeriodoDto periodo) {
    }

    /**
     * Período de premiação (#28): um turno ou um mês.
     *
     * @param codigo para pedir o ranking dele: {@code TURNO-1}, {@code MES-2026-05}
     * @param rodadas rodadas do período, em ordem
     * @param encerradas quantas delas já foram consolidadas
     * @param podio os 3 primeiros pelas rodadas consolidadas: vencedores se encerrado, parcial se em andamento,
     *     vazio se futuro
     */
    public record PeriodoDto(TipoPeriodo tipo, String codigo, String nome, List<Integer> rodadas, int encerradas,
            StatusPeriodo status, List<PodioDto> podio) {
    }

    /** Colocado no pódio de um período. */
    public record PodioDto(int posicao, Long usuarioId, String participante, Long timeId, String time,
            BigDecimal pontos, boolean eu) {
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
