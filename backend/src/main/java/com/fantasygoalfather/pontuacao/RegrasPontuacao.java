package com.fantasygoalfather.pontuacao;

import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.PartidaForaDaJanela;
import com.fantasygoalfather.regras.RegraScout;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Fotografia imutável das regras de uma temporada usadas no cálculo (docs/REGRAS.md): pesos dos scouts com as
 * posições em que pontuam e os parâmetros de {@code config_jogo} que afetam a pontuação.
 *
 * @param pesos peso por código de scout
 * @param multiplicadorCapitao pontos do capitão são multiplicados por este valor (ex.: 1,5)
 * @param minutosMinimosSg minutos em campo para o atleta ganhar o SG (1 = basta entrar)
 * @param partidaForaDaJanela tratamento da partida adiada ou antecipada para fora da janela da rodada
 */
public record RegrasPontuacao(Map<String, PesoScout> pesos, BigDecimal multiplicadorCapitao, int minutosMinimosSg,
        PartidaForaDaJanela partidaForaDaJanela) {

    public RegrasPontuacao {
        pesos = Map.copyOf(pesos);
        Objects.requireNonNull(multiplicadorCapitao, "multiplicadorCapitao");
        Objects.requireNonNull(partidaForaDaJanela, "partidaForaDaJanela");
    }

    /** Monta as regras a partir das tabelas {@code regra_scout} e {@code config_jogo} de uma temporada. */
    public static RegrasPontuacao de(Collection<RegraScout> regras, ConfigJogo config) {
        Map<String, PesoScout> pesos = new LinkedHashMap<>();
        for (RegraScout regra : regras) {
            pesos.put(regra.getCodigo(),
                    new PesoScout(regra.getCodigo(), regra.getPeso(), Set.copyOf(regra.getPosicoesAplicaveis())));
        }
        return new RegrasPontuacao(pesos, config.getMultiplicadorCapitao(), config.getMinutosMinimosSg(),
                config.getPartidaForaDaJanela());
    }

    /** Peso de um scout e as posições em que ele pontua. */
    public record PesoScout(String codigo, BigDecimal peso, Set<String> posicoes) {

        public PesoScout {
            Objects.requireNonNull(codigo, "codigo");
            Objects.requireNonNull(peso, "peso");
            posicoes = Set.copyOf(posicoes);
        }

        public boolean aplicaA(String posicao) {
            return posicoes.contains(posicao);
        }
    }
}
