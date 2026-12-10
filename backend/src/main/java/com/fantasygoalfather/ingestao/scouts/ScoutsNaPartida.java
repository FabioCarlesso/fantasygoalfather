package com.fantasygoalfather.ingestao.scouts;

import com.fantasygoalfather.pontuacao.ScoutsAtleta;
import java.util.Map;
import java.util.Set;

/**
 * Scouts gravados de um atleta numa partida, prontos para a pontuação ({@link #paraCalculo()}).
 *
 * @param clubeId clube pelo qual o atleta estava relacionado na partida (para somar os pontos do técnico)
 * @param posicao posição atual do atleta no catálogo (GOL, LAT, ZAG, MEI, ATA)
 * @param scouts quantidade por código (inclui correções manuais, que podem ser 0)
 * @param manuais códigos corrigidos pelo ADMIN (origem MANUAL)
 * @param participacaoManual minutos/entrou em campo corrigidos pelo ADMIN
 */
public record ScoutsNaPartida(long atletaId, String apelido, Long clubeId, String posicao, boolean entrouEmCampo,
        Integer minutos, Map<String, Integer> scouts, Set<String> manuais, boolean participacaoManual) {

    public ScoutsNaPartida {
        scouts = Map.copyOf(scouts);
        manuais = Set.copyOf(manuais);
    }

    /** Entrada do motor de pontuação ({@code CalculadoraPontuacao}). */
    public ScoutsAtleta paraCalculo() {
        return new ScoutsAtleta(atletaId, posicao, scouts, entrouEmCampo, minutos);
    }
}
