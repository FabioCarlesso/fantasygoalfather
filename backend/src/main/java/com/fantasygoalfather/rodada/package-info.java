/**
 * Ciclo da rodada (#18): máquina de estados ABERTO → FECHADO → EM_APURACAO → CONSOLIDADA, jobs agendados de
 * fechamento, apuração (parciais) e consolidação, suspensão por cartões e abertura da rodada seguinte. Os módulos
 * de times (#19) e de valorização (#23) entram pelos ganchos {@link com.fantasygoalfather.rodada.CicloTimes} e
 * {@link com.fantasygoalfather.rodada.ValorizacaoPrecos}.
 */
package com.fantasygoalfather.rodada;
