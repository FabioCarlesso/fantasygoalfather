package com.fantasygoalfather.ingestao.cartola;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Clube do Cartola (clubes.csv). Na Série A o Cartola grava só a sigla em {@code nome} e
 * {@code nome_fantasia} ("FLA"), então os nomes por extenso dos clubes da Série A 2026 ficam em
 * {@link #NOMES_SERIE_A_2026} para casar com o catálogo (ex.: "Atletico Paranaense" da API-Football).
 */
record ClubeCartola(Long id, String abreviacao, String nome, String nomeFantasia) {

    /** Nomes por extenso dos clubes da Série A 2026, pelo clube_id do Cartola. */
    static final Map<Long, List<String>> NOMES_SERIE_A_2026 = Map.ofEntries(
            Map.entry(262L, List.of("Flamengo")),
            Map.entry(263L, List.of("Botafogo")),
            Map.entry(264L, List.of("Corinthians")),
            Map.entry(265L, List.of("Bahia")),
            Map.entry(266L, List.of("Fluminense")),
            Map.entry(267L, List.of("Vasco da Gama", "Vasco")),
            Map.entry(275L, List.of("Palmeiras")),
            Map.entry(276L, List.of("São Paulo")),
            Map.entry(277L, List.of("Santos")),
            Map.entry(280L, List.of("Red Bull Bragantino", "RB Bragantino", "Bragantino")),
            Map.entry(282L, List.of("Atlético Mineiro", "Atlético-MG")),
            Map.entry(283L, List.of("Cruzeiro")),
            Map.entry(284L, List.of("Grêmio")),
            Map.entry(285L, List.of("Internacional")),
            Map.entry(287L, List.of("Vitória")),
            Map.entry(293L, List.of("Athletico Paranaense", "Atlético Paranaense", "Athletico-PR", "Atlético-PR")),
            Map.entry(294L, List.of("Coritiba")),
            Map.entry(315L, List.of("Chapecoense")),
            Map.entry(364L, List.of("Remo", "Clube do Remo")),
            Map.entry(2305L, List.of("Mirassol")));

    /** Clube conhecido só pelo ID e pela sigla (quando o vínculo roda sem o clubes.csv). */
    static ClubeCartola semNome(Long id, String abreviacao) {
        return new ClubeCartola(id, abreviacao, abreviacao, abreviacao);
    }

    /** Nomes usados para casar com o catálogo: os do arquivo que não são só a sigla, mais os conhecidos. */
    List<String> nomes() {
        List<String> nomes = new ArrayList<>(NOMES_SERIE_A_2026.getOrDefault(id, List.of()));
        for (String nomeArquivo : List.of(nomeFantasia == null ? "" : nomeFantasia, nome == null ? "" : nome)) {
            if (!nomeArquivo.isBlank() && !Nomes.iguais(nomeArquivo, abreviacao)) {
                nomes.add(nomeArquivo);
            }
        }
        return nomes;
    }
}
