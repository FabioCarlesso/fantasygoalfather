package com.fantasygoalfather.ingestao.cartola;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Normalização e comparação de nomes de atletas e clubes entre o Cartola e o catálogo. */
final class Nomes {

    private Nomes() {
    }

    /** Minúsculas, sem acentos, só letras e dígitos separados por um espaço: "Vitão" → "vitao". */
    static String normalizar(String nome) {
        if (nome == null) {
            return "";
        }
        String semAcento = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return semAcento.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    static List<String> tokens(String nome) {
        String normalizado = normalizar(nome);
        return normalizado.isEmpty() ? List.of() : Arrays.asList(normalizado.split(" "));
    }

    /** Mesmo nome depois de normalizar (e não vazio). */
    static boolean iguais(String a, String b) {
        String na = normalizar(a);
        return !na.isEmpty() && na.equals(normalizar(b));
    }

    /**
     * Um nome "cabe" no outro: as palavras do mais curto (pelo menos duas) aparecem na mesma ordem no mais
     * longo, e uma inicial casa com qualquer palavra que comece por ela. Ex.: "E. Brítez" cabe em
     * "Emanuel Fermín Brítez"; "Vasco" não cabe em nada (uma palavra só).
     */
    static boolean compativeis(String a, String b) {
        List<String> ta = tokens(a);
        List<String> tb = tokens(b);
        List<String> curto = ta.size() <= tb.size() ? ta : tb;
        List<String> longo = curto == ta ? tb : ta;
        return curto.size() >= 2 && cabe(curto, longo);
    }

    /** Todas as palavras de {@code curto} (uma ou mais) aparecem na mesma ordem em {@code longo}. */
    static boolean cabe(List<String> curto, List<String> longo) {
        if (curto.isEmpty()) {
            return false;
        }
        int j = 0;
        for (String palavra : curto) {
            while (j < longo.size() && !casa(palavra, longo.get(j))) {
                j++;
            }
            if (j == longo.size()) {
                return false;
            }
            j++;
        }
        return true;
    }

    private static boolean casa(String palavra, String outra) {
        if (palavra.length() == 1 || outra.length() == 1) {
            return palavra.charAt(0) == outra.charAt(0);
        }
        return palavra.equals(outra);
    }
}
