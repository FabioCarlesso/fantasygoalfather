package com.fantasygoalfather.liga;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Opções da liga, gravadas em JSON em {@code liga.config}. Os campos do mata-mata (#29) ficam nulos na liga de pontos
 * corridos.
 *
 * @param desempate critérios do ranking na ordem de aplicação; nulo: o padrão de docs/REGRAS.md §6
 * @param vagas mata-mata: 4, 8, 16 ou 32 times
 * @param rodadaInicial mata-mata: rodada da 1ª fase; cada fase seguinte é a rodada seguinte
 * @param chaveamento mata-mata: como o sorteio monta a chave
 * @param desempateMataMata mata-mata: critérios de desempate do confronto, na ordem
 * @param premiacaoMensal pontos corridos: mostra o ranking de cada mês (#28); nulo, desligada
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConfigLiga(List<CriterioDesempate> desempate, Integer vagas, Integer rodadaInicial,
        Chaveamento chaveamento, List<CriterioMataMata> desempateMataMata, Boolean premiacaoMensal) {

    /** Desempate padrão do mata-mata. */
    public static final List<CriterioMataMata> DESEMPATE_MATA_MATA = List.of(CriterioMataMata.PONTOS_TEMPORADA,
            CriterioMataMata.PATRIMONIO);

    public ConfigLiga {
        desempate = desempate == null ? List.of(CriterioDesempate.MAIOR_PONTUACAO, CriterioDesempate.PATRIMONIO)
                : desempate.stream().distinct().toList();
        desempateMataMata = desempateMataMata == null ? null : desempateMataMata.stream().distinct().toList();
    }

    /** Liga de pontos corridos, sem premiação mensal. */
    public ConfigLiga(List<CriterioDesempate> desempate) {
        this(desempate, null);
    }

    /** Liga de pontos corridos. */
    public ConfigLiga(List<CriterioDesempate> desempate, Boolean premiacaoMensal) {
        this(desempate, null, null, null, null, Boolean.TRUE.equals(premiacaoMensal) ? Boolean.TRUE : null);
    }

    /** Se a liga mostra o ranking de cada mês. */
    public boolean mensal() {
        return Boolean.TRUE.equals(premiacaoMensal);
    }

    /** Quantas fases o mata-mata tem (2 para 4 times, 3 para 8...). */
    public int fases() {
        return Integer.numberOfTrailingZeros(vagas);
    }
}
