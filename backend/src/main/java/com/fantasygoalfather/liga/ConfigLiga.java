package com.fantasygoalfather.liga;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Opções da liga, gravadas em JSON em {@code liga.config}. Os outros tipos de liga (#29) acrescentam campos aqui,
 * sem mudar a tabela.
 *
 * @param desempate critérios na ordem de aplicação; nulo: o padrão de docs/REGRAS.md §6
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConfigLiga(List<CriterioDesempate> desempate) {

    public ConfigLiga {
        desempate = desempate == null ? List.of(CriterioDesempate.MAIOR_PONTUACAO, CriterioDesempate.PATRIMONIO)
                : desempate.stream().distinct().toList();
    }
}
