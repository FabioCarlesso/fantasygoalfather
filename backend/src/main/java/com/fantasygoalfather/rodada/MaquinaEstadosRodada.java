package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.StatusRodada;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Transições válidas do ciclo da rodada:
 * <pre>
 * ABERTO ──▶ FECHADO ──▶ EM_APURACAO ──▶ CONSOLIDADA
 *   ▲           │
 *   └───────────┘ (reabrir o mercado: só o ADMIN)
 * </pre>
 * A volta de CONSOLIDADA não existe: a rodada seguinte já foi aberta em cima dos pontos consolidados (corrigir
 * depois disso é {@link CicloRodadaService#reprocessar reprocessamento}, que mantém o status).
 */
public final class MaquinaEstadosRodada {

    private static final Map<StatusRodada, Set<StatusRodada>> TRANSICOES = Map.of(
            StatusRodada.ABERTO, EnumSet.of(StatusRodada.FECHADO),
            StatusRodada.FECHADO, EnumSet.of(StatusRodada.EM_APURACAO, StatusRodada.ABERTO),
            StatusRodada.EM_APURACAO, EnumSet.of(StatusRodada.CONSOLIDADA),
            StatusRodada.CONSOLIDADA, EnumSet.noneOf(StatusRodada.class));

    private MaquinaEstadosRodada() {
    }

    /** Destinos permitidos a partir de {@code atual}. */
    public static Set<StatusRodada> permitidas(StatusRodada atual) {
        return Set.copyOf(TRANSICOES.get(atual));
    }

    public static boolean permitida(StatusRodada de, StatusRodada para) {
        return TRANSICOES.get(de).contains(para);
    }

    /** @throws TransicaoInvalidaException se a transição não é permitida */
    public static void validar(int rodada, StatusRodada de, StatusRodada para) {
        if (!permitida(de, para)) {
            throw new TransicaoInvalidaException("Rodada " + rodada + ": transição " + de + " → " + para
                    + " não é permitida (a partir de " + de + ": " + permitidas(de) + ")");
        }
    }
}
