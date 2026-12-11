package com.fantasygoalfather.escalacao;

/**
 * Código de cada regra da escalação, devolvido em {@code erros[].codigo} (e em {@code avisos[].codigo}) para o
 * front mostrar o erro no lugar certo: no slot da posição ({@code vaga}), no atleta ({@code atletaId}) ou no saldo.
 */
public enum RegraEscalacao {
    /** O esquema informado não existe na tabela {@code esquema}. */
    ESQUEMA_INVALIDO,
    /** Número de jogadores de uma posição diferente do que o esquema pede. */
    ESQUEMA_POSICAO,
    /** A escalação precisa de exatamente 1 técnico. */
    TECNICO_UNICO,
    /** Atleta informado não existe. */
    ATLETA_INEXISTENTE,
    /** O mesmo atleta aparece mais de uma vez. */
    ATLETA_REPETIDO,
    /** Atleta sem clube na Série A. */
    ATLETA_SEM_CLUBE,
    /** Atleta sem preço no mercado da rodada. */
    ATLETA_SEM_PRECO,
    /** Atleta contundido, suspenso ou nulo: erro se {@code bloquear_indisponivel}, senão só aviso. */
    ATLETA_INDISPONIVEL,
    /** Custo da escalação acima do patrimônio. */
    PATRIMONIO_INSUFICIENTE,
    /** Capitão não informado. */
    CAPITAO_AUSENTE,
    /** O capitão precisa ser um dos titulares escalados. */
    CAPITAO_FORA_DO_TIME,
    /** O técnico não pode ser capitão. */
    CAPITAO_TECNICO,
    /** Reservas desligadas na temporada ({@code config_jogo.reservas}). */
    RESERVAS_DESATIVADAS,
    /** Técnico não tem reserva. */
    RESERVA_TECNICO,
    /** Mais de um reserva na mesma posição. */
    RESERVA_POSICAO_REPETIDA,
    /** Reserva de uma posição que o esquema não tem. */
    RESERVA_SEM_TITULAR,
    /** Reserva mais caro que o titular mais barato da posição. */
    RESERVA_CARO,
    /** Reserva de luxo desligada na temporada ({@code config_jogo.reserva_luxo} ou as reservas). */
    RESERVA_LUXO_DESATIVADA,
    /** O reserva de luxo não está entre os reservas. */
    RESERVA_LUXO_FORA_DO_BANCO,
    /** Mercado fechado: nenhuma alteração é aceita (HTTP 423). */
    MERCADO_FECHADO
}
