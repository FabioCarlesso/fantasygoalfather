package com.fantasygoalfather.liga;

import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Chave do mata-mata (#29). Pura (sem banco): recebe o sorteio e os resultados das rodadas consolidadas e devolve as
 * fases com os confrontos e os vencedores.
 * <p>
 * Cada fase é uma rodada: a 1ª é a rodada inicial e cada fase seguinte, a rodada seguinte. No confronto passa quem
 * escalou contra quem não escalou; senão, quem fez mais pontos na rodada; empatando, os critérios de desempate da
 * liga e, por último, o melhor cabeça de chave (a menor semente). Fase cuja rodada não foi consolidada fica sem
 * vencedor.
 */
public final class CalculadoraMataMata {

    private CalculadoraMataMata() {
    }

    /** Vaga sorteada: a posição na chave (1 enfrenta 2, 3 enfrenta 4...) e a semente (1 = melhor cabeça de chave). */
    public record Vaga(int posicao, int semente, Participante participante) {
    }

    /** Como o vencedor foi decidido. */
    public enum Motivo {
        /** Mais pontos na rodada. */
        PONTOS,
        /** O outro não escalou. */
        NAO_ESCALOU,
        /** Empate em pontos, decidido por um critério da liga ({@link Confronto#criterio()}). */
        DESEMPATE,
        /** Empate em tudo: passou a menor semente. */
        CABECA_DE_CHAVE
    }

    /**
     * Um dos lados do confronto.
     *
     * @param pontos na rodada; nulo enquanto ela não for consolidada
     * @param escalou tem escalação na rodada
     */
    public record Lado(Participante participante, int semente, BigDecimal pontos, boolean escalou) {
    }

    /**
     * Confronto de uma fase. Lado nulo: ainda depende do vencedor da fase anterior.
     *
     * @param vencedor nulo enquanto não decidido
     * @param criterio o critério que desempatou, só com {@link Motivo#DESEMPATE}
     */
    public record Confronto(int numero, Lado a, Lado b, Lado vencedor, Motivo motivo, CriterioMataMata criterio) {
    }

    public record Fase(int numero, int rodada, List<Confronto> confrontos) {
    }

    /**
     * Fases da chave, da primeira à final.
     *
     * @param vagas na ordem da posição
     * @param consolidadas rodadas consolidadas da temporada
     * @param escalados times com escalação, por rodada
     */
    public static List<Fase> fases(List<Vaga> vagas, int rodadaInicial, List<CriterioMataMata> desempate,
            Set<Integer> consolidadas, Map<Integer, Set<Long>> escalados) {
        List<Fase> fases = new ArrayList<>();
        // Quem está em cada posição da fase: na 1ª, as vagas; depois, os vencedores (nulo se não decidido).
        List<Vaga> naFase = new ArrayList<>(vagas);
        for (int numero = 1; naFase.size() > 1; numero++) {
            int rodada = rodadaInicial + numero - 1;
            boolean consolidada = consolidadas.contains(rodada);
            Set<Long> escaladosNaRodada = escalados.getOrDefault(rodada, Set.of());
            List<Confronto> confrontos = new ArrayList<>();
            List<Vaga> proxima = new ArrayList<>();
            for (int i = 0; i < naFase.size(); i += 2) {
                Lado a = lado(naFase.get(i), rodada, consolidada, escaladosNaRodada);
                Lado b = lado(naFase.get(i + 1), rodada, consolidada, escaladosNaRodada);
                Confronto confronto = consolidada && a != null && b != null ? decidir(i / 2 + 1, a, b, rodada, desempate)
                        : new Confronto(i / 2 + 1, a, b, null, null, null);
                confrontos.add(confronto);
                proxima.add(confronto.vencedor() == null ? null
                        : confronto.vencedor() == a ? naFase.get(i) : naFase.get(i + 1));
            }
            fases.add(new Fase(numero, rodada, confrontos));
            naFase = proxima;
        }
        return fases;
    }

    /** Campeão: o vencedor da final, ou nulo. */
    public static Participante campeao(List<Fase> fases) {
        if (fases.isEmpty()) {
            return null;
        }
        Lado vencedor = fases.getLast().confrontos().getFirst().vencedor();
        return vencedor == null ? null : vencedor.participante();
    }

    /**
     * Ordem das sementes para o chaveamento por ranking: pontos na temporada até {@code ateRodada}, os critérios do
     * mata-mata e, se tudo empatar, o nome e o ID (para a ordem ser sempre a mesma).
     */
    public static List<Participante> classificar(List<Participante> participantes, Integer ateRodada,
            List<CriterioMataMata> desempate) {
        Comparator<Participante> ordem = Comparator.comparing((Participante p) -> p.pontosAte(ateRodada),
                Comparator.reverseOrder());
        for (CriterioMataMata criterio : desempate) {
            ordem = ordem.thenComparing((Participante p) -> valor(criterio, p, ateRodada),
                    Comparator.nullsLast(Comparator.reverseOrder()));
        }
        return participantes.stream()
                .sorted(ordem.thenComparing(Participante::rotulo, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Participante::usuarioId))
                .toList();
    }

    /**
     * Posição na chave de cada semente, para os melhores só se cruzarem no fim: com 8, a ordem é 1, 8, 4, 5, 2, 7,
     * 3, 6 (1 x 8, 4 x 5, 2 x 7, 3 x 6, e 1 e 2 só na final).
     *
     * @return as sementes na ordem das posições
     */
    public static List<Integer> sementesPorPosicao(int vagas) {
        List<Integer> ordem = List.of(1);
        for (int tamanho = 2; tamanho <= vagas; tamanho *= 2) {
            List<Integer> maior = new ArrayList<>();
            for (int semente : ordem) {
                maior.add(semente);
                maior.add(tamanho + 1 - semente);
            }
            ordem = maior;
        }
        return ordem;
    }

    private static Lado lado(Vaga vaga, int rodada, boolean consolidada, Set<Long> escalados) {
        if (vaga == null) {
            return null;
        }
        Participante p = vaga.participante();
        return new Lado(p, vaga.semente(), consolidada ? p.pontosNa(rodada) : null,
                p.timeId() != null && escalados.contains(p.timeId()));
    }

    private static Confronto decidir(int numero, Lado a, Lado b, int rodada, List<CriterioMataMata> desempate) {
        if (a.escalou() != b.escalou()) {
            return new Confronto(numero, a, b, a.escalou() ? a : b, Motivo.NAO_ESCALOU, null);
        }
        int pontos = a.pontos().compareTo(b.pontos());
        if (pontos != 0) {
            return new Confronto(numero, a, b, pontos > 0 ? a : b, Motivo.PONTOS, null);
        }
        for (CriterioMataMata criterio : desempate) {
            BigDecimal va = valor(criterio, a.participante(), rodada);
            BigDecimal vb = valor(criterio, b.participante(), rodada);
            // Sem valor (sem time, sem patrimônio) perde para quem tem.
            int comparacao = va == null ? (vb == null ? 0 : -1) : vb == null ? 1 : va.compareTo(vb);
            if (comparacao != 0) {
                return new Confronto(numero, a, b, comparacao > 0 ? a : b, Motivo.DESEMPATE, criterio);
            }
        }
        return new Confronto(numero, a, b, a.semente() < b.semente() ? a : b, Motivo.CABECA_DE_CHAVE, null);
    }

    private static BigDecimal valor(CriterioMataMata criterio, Participante p, Integer rodada) {
        return switch (criterio) {
            case PONTOS_TEMPORADA -> p.pontosAte(rodada);
            case MAIOR_PONTUACAO -> p.maiorPontuacaoAte(rodada);
            case PATRIMONIO -> p.patrimonioEm(rodada);
        };
    }
}
