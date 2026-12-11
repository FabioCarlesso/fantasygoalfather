package com.fantasygoalfather.parciais;

import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.liga.LigaDtos.LinhaRankingDto;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Representações das parciais na API. */
public final class ParciaisDtos {

    private ParciaisDtos() {
    }

    /** O que o atleta fez (ou vai fazer) na rodada. */
    public enum Situacao {
        NAO_JOGOU_AINDA,
        /** Partida em andamento, ou que já devia ter começado. */
        JOGANDO,
        /** Partida encerrada, com os scouts ainda por chegar ou por apurar. */
        AGUARDANDO_SCOUTS,
        JOGOU,
        /** A partida terminou e ele não entrou em campo. */
        NAO_ENTROU,
        /** O clube não joga na rodada (ou o jogo foi adiado ou cancelado). */
        SEM_JOGO
    }

    /**
     * Rodada das parciais.
     *
     * @param rodada nulo se o mercado da 1ª rodada ainda está aberto: não há o que mostrar
     * @param emAndamento mercado fechado e rodada por consolidar: os pontos ainda mudam
     * @param atualizadoEm última apuração dos pontos
     */
    public record RodadaParcialDto(int temporada, Integer rodada, StatusRodada status, boolean emAndamento,
            Instant atualizadoEm) {
    }

    /**
     * @param meuTime nulo se o usuário não tem time (ou não há rodada)
     * @param liga nulo se o usuário não está em nenhuma liga (ou não há rodada)
     */
    public record ParciaisDto(RodadaParcialDto rodada, TimeParcialDto meuTime, LigaParcialDto liga) {
    }

    /** Todos os atletas com pontos na rodada, do maior para o menor. */
    public record AtletasParciaisDto(RodadaParcialDto rodada, List<AtletaParcialDto> atletas) {
    }

    /** Parcial de um time; {@code time} nulo se não há rodada. */
    public record ParcialDoTimeDto(RodadaParcialDto rodada, TimeParcialDto time) {
    }

    /** Classificação com a rodada somada ao geral, na ordem do geral. */
    public record LigaParcialDto(Long id, String nome, List<LinhaRankingDto> linhas) {
    }

    /**
     * Time na rodada.
     *
     * @param pontos parciais, ou os finais se a rodada foi consolidada
     * @param jogaram atletas com o jogo já terminado e apurado (entrando em campo ou não)
     * @param atletas titulares; vazio se o time não escalou
     * @param reservas reservas por posição (#55)
     * @param substituicoes reservas que entraram no lugar de titulares até agora
     */
    public record TimeParcialDto(Long id, String nome, String esquema, BigDecimal pontos, int jogaram,
            List<AtletaParcialDto> atletas, List<AtletaParcialDto> reservas, List<SubstituicaoDto> substituicoes) {
    }

    /** O titular {@code saiu} deu lugar ao reserva {@code entrou}; {@code luxo}: pela regra do reserva de luxo. */
    public record SubstituicaoDto(Long saiu, Long entrou, boolean luxo) {
    }

    /**
     * Atleta na rodada.
     *
     * @param clube abreviação
     * @param partida jogo do clube na rodada, ou nulo
     * @param foraDaJanela a partida foi adiada, antecipada ou remarcada para fora da rodada
     * @param pontos nulo se ainda não pontuou
     * @param pontosNoTime pontos que o atleta dá ao time: os do capitão já multiplicados
     */
    public record AtletaParcialDto(Long id, String apelido, String posicao, String clube, PartidaParcialDto partida,
            Situacao situacao, boolean foraDaJanela, BigDecimal pontos, BigDecimal pontosNoTime, boolean capitao,
            List<ScoutParcialDto> scouts) {
    }

    public record PartidaParcialDto(String mandante, String visitante, Integer placarMandante,
            Integer placarVisitante, Instant dataHora, StatusPartida status) {
    }

    /** Scout do atleta, com os pontos que ele vale (quantidade × peso). */
    public record ScoutParcialDto(String codigo, int quantidade, BigDecimal pontos) {
    }
}
