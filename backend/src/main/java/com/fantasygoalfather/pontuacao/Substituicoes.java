package com.fantasygoalfather.pontuacao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reservas por posição (docs/REGRAS.md §1, #55). Puro: recebe os titulares e os reservas com os pontos e a
 * situação de cada um e devolve quem pontua para o time.
 *
 * <p>Um reserva entra no lugar de um titular da mesma posição quando:
 * <ul>
 * <li>o titular está fora em definitivo ({@link Escalado#fora}): não entrou em campo, ou o clube não jogou;</li>
 * <li>o reserva entrou em campo ({@link Escalado#entrou});</li>
 * <li>o reserva fez <b>mais</b> pontos que o titular (que vale 0, ou o cartão que levou no banco). Como no Cartola
 * 2026: nos arquivos do grupo, nenhum reserva com 0 ou menos entrou no lugar do titular ausente.</li>
 * </ul>
 * Com mais de um titular fora na posição, o reserva entra no lugar do que fez menos pontos. O reserva que
 * substitui o capitão não herda a braçadeira: o time fica sem o bônus do capitão.
 */
public final class Substituicoes {

    private Substituicoes() {
    }

    /**
     * Atleta escalado (titular ou reserva) com o que fez na rodada.
     *
     * @param pontos pontos que daria ao time (0 se não pontuou)
     * @param fora titular sem chance de jogar: a partida terminou sem ele em campo, ou o clube não joga
     * @param entrou entrou em campo (para o reserva poder entrar)
     */
    public record Escalado(long id, String posicao, BigDecimal pontos, boolean fora, boolean entrou) {
    }

    /** O titular {@code saiu} deu lugar ao reserva {@code entrou}. */
    public record Troca(long saiu, long entrou) {
    }

    /**
     * @param pontuam pontos de quem conta para o time: os titulares que ficaram e os reservas que entraram, para
     *     {@link CalculadoraPontuacao#pontosTime}
     * @param capitao o capitão, ou nulo se ele foi substituído (ou não está entre os titulares)
     */
    public record Resultado(Map<Long, BigDecimal> pontuam, Long capitao, List<Troca> trocas) {
    }

    public static Resultado aplicar(List<Escalado> titulares, List<Escalado> reservas, Long capitaoId) {
        Map<Long, BigDecimal> pontuam = new LinkedHashMap<>();
        titulares.forEach(t -> pontuam.put(t.id(), t.pontos()));
        List<Troca> trocas = new ArrayList<>();
        List<Escalado> disponiveis = new ArrayList<>(titulares);
        for (Escalado reserva : reservas) {
            if (!reserva.entrou()) {
                continue;
            }
            disponiveis.stream()
                    .filter(t -> t.fora() && Objects.equals(t.posicao(), reserva.posicao()))
                    .filter(t -> reserva.pontos().compareTo(t.pontos()) > 0)
                    .min(Comparator.comparing(Escalado::pontos))
                    .ifPresent(titular -> {
                        disponiveis.remove(titular);
                        pontuam.remove(titular.id());
                        pontuam.put(reserva.id(), reserva.pontos());
                        trocas.add(new Troca(titular.id(), reserva.id()));
                    });
        }
        Long capitao = capitaoId != null && pontuam.containsKey(capitaoId)
                && titulares.stream().anyMatch(t -> t.id() == capitaoId) ? capitaoId : null;
        return new Resultado(pontuam, capitao, List.copyOf(trocas));
    }
}
