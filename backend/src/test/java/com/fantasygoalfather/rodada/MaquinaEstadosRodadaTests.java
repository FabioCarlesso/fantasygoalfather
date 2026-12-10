package com.fantasygoalfather.rodada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fantasygoalfather.catalogo.StatusRodada;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MaquinaEstadosRodadaTests {

    private static final Set<String> VALIDAS = Set.of(
            "ABERTO>FECHADO", "FECHADO>EM_APURACAO", "FECHADO>ABERTO", "EM_APURACAO>CONSOLIDADA");

    @Test
    void soAsTransicoesDoCicloSaoPermitidas() {
        for (StatusRodada de : StatusRodada.values()) {
            for (StatusRodada para : StatusRodada.values()) {
                boolean esperada = VALIDAS.contains(de + ">" + para);
                assertThat(MaquinaEstadosRodada.permitida(de, para)).as(de + " → " + para).isEqualTo(esperada);
                if (!esperada) {
                    assertThatThrownBy(() -> MaquinaEstadosRodada.validar(1, de, para))
                            .isInstanceOf(TransicaoInvalidaException.class)
                            .hasMessageContaining(de + " → " + para);
                }
            }
        }
        assertThat(MaquinaEstadosRodada.permitidas(StatusRodada.CONSOLIDADA)).isEmpty();
    }
}
