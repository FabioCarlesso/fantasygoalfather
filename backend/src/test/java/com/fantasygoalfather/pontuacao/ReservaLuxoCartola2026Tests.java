package com.fantasygoalfather.pontuacao;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fantasygoalfather.pontuacao.Substituicoes.Escalado;
import com.fantasygoalfather.pontuacao.Substituicoes.Resultado;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Reserva de luxo (#33) contra o Cartola 2026: com as escalações do grupo em que havia reserva de luxo, a regra de
 * {@link Substituicoes} reproduz a pontuação oficial do time.
 *
 * <p>A amostra ({@code src/test/resources/cartola-2026/reserva_luxo.json}) vem de {@code data/cartola/2026/api/time/id}.
 * O Cartola devolve o time <b>depois</b> das trocas (o luxo que entrou aparece entre os titulares, quem saiu no
 * banco, e o capitão é quem ficou com a braçadeira), então a amostra desfaz a troca da posição do luxo para voltar à
 * escalação original. Ficam só os titulares da posição do luxo e o capitão; {@code demais} soma os outros
 * titulares. De 567 escalações com luxo, 70 ficaram de fora por não dar para desfazer a troca sem ambiguidade (o
 * {@code reserva_luxo_id} não estava no time nem no banco, ou não havia quem saiu na posição).
 */
class ReservaLuxoCartola2026Tests {

    private static final BigDecimal MEIO = new BigDecimal("0.5");
    private static final BigDecimal TOLERANCIA = new BigDecimal("0.02");

    private record Caso(int rodada, BigDecimal pontos, long capitao, long luxo, BigDecimal demais,
            List<Escalado> titulares, List<Escalado> reservas) {
    }

    @Test
    void reproduzAPontuacaoDosTimesComReservaDeLuxo() {
        List<Caso> casos = casos();
        List<String> divergencias = new ArrayList<>();
        int luxoEntrou = 0;
        int capitaoHerdado = 0;
        for (Caso caso : casos) {
            Resultado r = Substituicoes.aplicar(caso.titulares(), caso.reservas(), caso.capitao(), caso.luxo());
            BigDecimal total = caso.demais()
                    .add(r.pontuam().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                    .add(r.capitao() == null ? BigDecimal.ZERO : r.pontuam().get(r.capitao()).multiply(MEIO));
            if (total.subtract(caso.pontos()).abs().compareTo(TOLERANCIA) > 0) {
                divergencias.add("rodada %d, luxo %d: oficial %s, calculado %s".formatted(caso.rodada(), caso.luxo(),
                        caso.pontos(), total));
            }
            luxoEntrou += (int) r.trocas().stream().filter(Substituicoes.Troca::luxo).count();
            capitaoHerdado += r.capitao() != null && r.capitao() == caso.luxo() ? 1 : 0;
        }
        assertThat(casos).hasSize(497);
        assertThat(luxoEntrou).as("trocas de luxo com o titular em campo").isGreaterThan(250);
        assertThat(capitaoHerdado).as("luxo que herdou a braçadeira").isGreaterThan(50);
        assertThat(divergencias).isEmpty();
    }

    private static List<Caso> casos() {
        try (InputStream in = ReservaLuxoCartola2026Tests.class
                .getResourceAsStream("/cartola-2026/reserva_luxo.json")) {
            List<Caso> casos = new ArrayList<>();
            for (JsonNode c : new ObjectMapper().readTree(in)) {
                casos.add(new Caso(c.get("rodada").asInt(), c.get("pontos").decimalValue(),
                        c.get("capitao_id").asLong(), c.get("reserva_luxo_id").asLong(), c.get("demais").decimalValue(),
                        escalados(c.get("titulares"), true), escalados(c.get("reservas"), false)));
            }
            return casos;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static List<Escalado> escalados(JsonNode lista, boolean titulares) {
        List<Escalado> escalados = new ArrayList<>();
        for (JsonNode a : lista) {
            boolean entrou = a.get("entrou_em_campo").asBoolean();
            escalados.add(new Escalado(a.get("atleta_id").asLong(), AmostraCartola2026.posicao(a.get("posicao_id").asInt()),
                    a.get("pontos_num").decimalValue(), titulares && !entrou, entrou));
        }
        return escalados;
    }
}
