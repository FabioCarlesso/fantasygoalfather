package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.Rodada;

/**
 * Gancho do ciclo da rodada para o módulo de times (#19): pontos dos times, patrimônio e cópia das escalações.
 * Zero, um ou mais beans; o ciclo chama todos, na ordem do Spring ({@code @Order}).
 * <p>
 * Os dois métodos rodam numa transação aberta pelo ciclo (use a propagação padrão, {@code REQUIRED}): se um
 * deles lança exceção, a transação é desfeita e o passo inteiro é repetido na próxima execução do job. Por
 * isso eles precisam ser idempotentes.
 */
public interface CicloTimes {
    /** Na consolidação, depois de gravar atleta_rodada.pontos da rodada. Deve ser idempotente. */
    void consolidar(Rodada rodada);
    /** Ao abrir o mercado da rodada (depois de criar os preços dela em atleta_rodada). Deve ser idempotente. */
    void abrirRodada(Rodada rodada);
}
