package com.fantasygoalfather.pontuacao;

import java.util.Map;
import java.util.Objects;

/**
 * Scouts normalizados de um atleta (ou técnico) numa partida, já sem nada do fornecedor de dados.
 *
 * @param atletaId ID do atleta no sistema
 * @param posicao código da posição (GOL, LAT, ZAG, MEI, ATA, TEC)
 * @param scouts quantidade por código de scout (G, A, SG, V...); scouts ausentes valem 0
 * @param entrouEmCampo se o atleta entrou em campo; quem não entrou só pontua scouts recebidos fora de campo
 *        (ex.: cartão no banco), nunca o SG
 * @param minutosJogados minutos em campo, ou {@code null} quando o fornecedor não informa (aí basta ter entrado
 *        para ganhar o SG)
 */
public record ScoutsAtleta(long atletaId, String posicao, Map<String, Integer> scouts, boolean entrouEmCampo,
        Integer minutosJogados) {

    public ScoutsAtleta {
        Objects.requireNonNull(posicao, "posicao");
        scouts = scouts == null ? Map.of() : Map.copyOf(scouts);
    }

    /** Atalho para quando o fornecedor não informa os minutos jogados. */
    public ScoutsAtleta(long atletaId, String posicao, Map<String, Integer> scouts, boolean entrouEmCampo) {
        this(atletaId, posicao, scouts, entrouEmCampo, null);
    }

    public int quantidade(String codigo) {
        return scouts.getOrDefault(codigo, 0);
    }
}
