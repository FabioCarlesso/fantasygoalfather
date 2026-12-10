/**
 * Ingestão de scouts (#16): busca {@code fixtures/players} e {@code fixtures/events} da API-Football, converte
 * nos scouts do Cartola ({@link com.fantasygoalfather.ingestao.scouts.ConversorScouts}) e grava em
 * {@code participacao_partida} e {@code scout_atleta_partida}. Ponto de entrada:
 * {@link com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService}; leitura para a pontuação:
 * {@link com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio#daPartida(long)}.
 */
package com.fantasygoalfather.ingestao.scouts;
