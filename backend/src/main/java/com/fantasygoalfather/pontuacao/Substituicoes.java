package com.fantasygoalfather.pontuacao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Reservas por posição (#55) e reserva de luxo (#33), como no Cartola 2026 (docs/REGRAS.md §1.1 e §1.2). Puro:
 * recebe os titulares e os reservas com os pontos e a situação de cada um e devolve quem pontua para o time.
 *
 * <p><b>Troca comum.</b> Um reserva entra no lugar de um titular da mesma posição quando:
 * <ul>
 * <li>o titular está fora em definitivo ({@link Escalado#fora}): não entrou em campo, ou o clube não jogou;</li>
 * <li>o reserva entrou em campo ({@link Escalado#entrou});</li>
 * <li>o reserva fez <b>mais</b> pontos que o titular (que vale 0, ou o cartão que levou no banco). Nos arquivos do
 * grupo, nenhum reserva com 0 ou menos entrou no lugar do titular ausente.</li>
 * </ul>
 * Com mais de um titular fora na posição, o reserva entra no lugar do que fez menos pontos.
 *
 * <p><b>Reserva de luxo.</b> Se não entrou pela troca comum, o reserva de luxo entra no lugar do titular da
 * posição que fez menos pontos, mesmo tendo jogado, quando entrou em campo, fez <b>mais</b> pontos que ele (no
 * empate fica o titular) e nenhum titular da posição ficou fora sem substituto.
 *
 * <p><b>Capitão.</b> O reserva que entra no lugar do capitão herda a braçadeira, como no Cartola: nos arquivos do
 * grupo, o capitão do time passa a ser o reserva e o bônus vale sobre os pontos dele.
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

    /** O titular {@code saiu} deu lugar ao reserva {@code entrou}; {@code luxo}: pela regra do reserva de luxo. */
    public record Troca(long saiu, long entrou, boolean luxo) {

        public Troca(long saiu, long entrou) {
            this(saiu, entrou, false);
        }
    }

    /**
     * @param pontuam pontos de quem conta para o time: os titulares que ficaram e os reservas que entraram, para
     *     {@link CalculadoraPontuacao#pontosTime}
     * @param capitao o capitão (o reserva que entrou no lugar dele, se foi substituído), ou nulo se não há
     */
    public record Resultado(Map<Long, BigDecimal> pontuam, Long capitao, List<Troca> trocas) {
    }

    public static Resultado aplicar(List<Escalado> titulares, List<Escalado> reservas, Long capitaoId) {
        return aplicar(titulares, reservas, capitaoId, null);
    }

    /** @param luxoId o reserva de luxo, um dos {@code reservas} (ou nulo) */
    public static Resultado aplicar(List<Escalado> titulares, List<Escalado> reservas, Long capitaoId, Long luxoId) {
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
                    .ifPresent(titular -> trocar(titular, reserva, false, disponiveis, pontuam, trocas));
        }
        Optional<Escalado> luxo = reservas.stream().filter(r -> luxoId != null && r.id() == luxoId).findFirst();
        if (luxo.isPresent() && luxo.get().entrou() && trocas.stream().noneMatch(t -> t.entrou() == luxoId)) {
            Escalado reserva = luxo.get();
            List<Escalado> daPosicao = disponiveis.stream()
                    .filter(t -> Objects.equals(t.posicao(), reserva.posicao())).toList();
            if (daPosicao.stream().noneMatch(Escalado::fora)) {
                daPosicao.stream()
                        .min(Comparator.comparing(Escalado::pontos))
                        .filter(t -> reserva.pontos().compareTo(t.pontos()) > 0)
                        .ifPresent(titular -> trocar(titular, reserva, true, disponiveis, pontuam, trocas));
            }
        }
        Long capitao = null;
        if (capitaoId != null && titulares.stream().anyMatch(t -> t.id() == capitaoId)) {
            capitao = trocas.stream().filter(t -> t.saiu() == capitaoId).map(Troca::entrou).findFirst()
                    .orElse(capitaoId);
        }
        return new Resultado(pontuam, capitao, List.copyOf(trocas));
    }

    private static void trocar(Escalado titular, Escalado reserva, boolean luxo, List<Escalado> disponiveis,
            Map<Long, BigDecimal> pontuam, List<Troca> trocas) {
        disponiveis.remove(titular);
        pontuam.remove(titular.id());
        pontuam.put(reserva.id(), reserva.pontos());
        trocas.add(new Troca(titular.id(), reserva.id(), luxo));
    }
}
