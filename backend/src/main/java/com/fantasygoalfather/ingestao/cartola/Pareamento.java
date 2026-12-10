package com.fantasygoalfather.ingestao.cartola;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Pareia dois conjuntos por critérios em níveis, do mais estrito ao mais frouxo. Em cada nível um par só é
 * aceito quando é inequívoco nos dois sentidos: o item da esquerda casa com um único da direita e vice-versa.
 * Havendo mais de um candidato, o desempate (ex.: mesmo grupo de posição) tenta reduzir a um. Os pareados
 * saem dos níveis seguintes; o que sobra ambíguo fica pendente para o vínculo manual.
 */
final class Pareamento {

    private Pareamento() {
    }

    static <A, B> Map<A, B> parear(Collection<A> esquerda, Collection<B> direita, List<BiPredicate<A, B>> niveis,
            BiPredicate<A, B> desempate) {
        Map<A, B> pares = new LinkedHashMap<>();
        List<A> restantesA = new ArrayList<>(esquerda);
        List<B> restantesB = new ArrayList<>(direita);
        for (BiPredicate<A, B> nivel : niveis) {
            Map<A, B> doNivel = new LinkedHashMap<>();
            for (A a : restantesA) {
                List<B> candidatos = desempatar(restantesB.stream().filter(b -> nivel.test(a, b)).toList(),
                        b -> desempate.test(a, b));
                if (candidatos.size() != 1) {
                    continue;
                }
                B b = candidatos.getFirst();
                List<A> reversos = desempatar(restantesA.stream().filter(x -> nivel.test(x, b)).toList(),
                        x -> desempate.test(x, b));
                if (reversos.size() == 1 && reversos.getFirst() == a) {
                    doNivel.put(a, b);
                }
            }
            pares.putAll(doNivel);
            restantesA.removeAll(doNivel.keySet());
            restantesB.removeAll(doNivel.values());
        }
        return pares;
    }

    private static <T> List<T> desempatar(List<T> candidatos, Predicate<T> preferido) {
        if (candidatos.size() <= 1) {
            return candidatos;
        }
        List<T> preferidos = candidatos.stream().filter(preferido).toList();
        return preferidos.isEmpty() ? candidatos : preferidos;
    }
}
