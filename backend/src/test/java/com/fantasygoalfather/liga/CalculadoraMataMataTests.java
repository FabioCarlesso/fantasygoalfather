package com.fantasygoalfather.liga;

import static com.fantasygoalfather.liga.CriterioMataMata.MAIOR_PONTUACAO;
import static com.fantasygoalfather.liga.CriterioMataMata.PATRIMONIO;
import static com.fantasygoalfather.liga.CriterioMataMata.PONTOS_TEMPORADA;
import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.liga.CalculadoraMataMata.Confronto;
import com.fantasygoalfather.liga.CalculadoraMataMata.Fase;
import com.fantasygoalfather.liga.CalculadoraMataMata.Motivo;
import com.fantasygoalfather.liga.CalculadoraMataMata.Vaga;
import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.CalculadoraRanking.Resultado;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class CalculadoraMataMataTests {

    private static final BigDecimal INICIAL = new BigDecimal("100");
    private static final List<CriterioMataMata> PADRAO = ConfigLiga.DESEMPATE_MATA_MATA;

    @Test
    void oitoTimesJogamTresFasesAteOCampeao() {
        // Rodadas 5, 6 e 7. Na 5, o time i faz 10 * i pontos: passa sempre o de ID maior do confronto.
        List<Participante> times = new ArrayList<>();
        for (long id = 1; id <= 8; id++) {
            times.add(time(id, Map.of(5, id * 10.0, 6, 100.0 - id, 7, id * 3.0)));
        }
        List<Fase> fases = CalculadoraMataMata.fases(vagas(times), 5, PADRAO, Set.of(5, 6, 7), todosEscalaram(times));

        assertThat(fases).extracting(Fase::rodada).containsExactly(5, 6, 7);
        assertThat(fases).extracting(f -> f.confrontos().size()).containsExactly(4, 2, 1);
        // Fase 1: 1x2, 3x4, 5x6, 7x8 → 2, 4, 6, 8. Fase 2 (menor ID faz mais pontos): 2x4, 6x8 → 2, 6.
        // Final (rodada 7, 3 * ID): 2x6 → 6.
        assertThat(vencedores(fases.get(0))).containsExactly(2L, 4L, 6L, 8L);
        assertThat(vencedores(fases.get(1))).containsExactly(2L, 6L);
        assertThat(vencedores(fases.get(2))).containsExactly(6L);
        assertThat(fases.get(2).confrontos().getFirst().motivo()).isEqualTo(Motivo.PONTOS);
        assertThat(CalculadoraMataMata.campeao(fases).usuarioId()).isEqualTo(6L);
    }

    @Test
    void faseSemRodadaConsolidadaFicaSemVencedorEAProximaADefinir() {
        List<Participante> times = LongStream.rangeClosed(1, 4).mapToObj(id -> time(id, Map.of(5, id * 1.0)))
                .toList();

        List<Fase> naoConsolidada = CalculadoraMataMata.fases(vagas(times), 5, PADRAO, Set.of(), Map.of());
        Confronto primeiro = naoConsolidada.getFirst().confrontos().getFirst();
        assertThat(primeiro.vencedor()).isNull();
        assertThat(primeiro.a().pontos()).isNull();
        assertThat(naoConsolidada.get(1).confrontos().getFirst().a()).isNull();
        assertThat(CalculadoraMataMata.campeao(naoConsolidada)).isNull();

        // Fase 1 consolidada: a final já tem os dois lados, mas ainda não tem vencedor.
        List<Fase> meio = CalculadoraMataMata.fases(vagas(times), 5, PADRAO, Set.of(5), todosEscalaram(times));
        Confronto finalSemRodada = meio.get(1).confrontos().getFirst();
        assertThat(finalSemRodada.a().participante().usuarioId()).isEqualTo(2L);
        assertThat(finalSemRodada.b().participante().usuarioId()).isEqualTo(4L);
        assertThat(finalSemRodada.vencedor()).isNull();
    }

    @Test
    void quemNaoEscalouPerdeMesmoComMaisPontos() {
        // O 1 não escalou (fica com 0); o 2 escalou e fez 0: passa o 2.
        List<Participante> times = List.of(time(1, Map.of()), time(2, Map.of(5, 0.0)));
        Map<Integer, Set<Long>> escalados = Map.of(5, Set.of(2L));

        Confronto confronto = unico(times, Set.of(5), escalados, PADRAO);

        assertThat(confronto.vencedor().participante().usuarioId()).isEqualTo(2L);
        assertThat(confronto.motivo()).isEqualTo(Motivo.NAO_ESCALOU);
    }

    @Test
    void empateEmPontosSegueOsCriteriosNaOrdemDaLiga() {
        // Rodada 5 empatada em 50. Antes: o 1 somou mais na temporada; o 2 tem mais patrimônio e o maior pico.
        Participante um = time(1, Map.of(1, 60.0, 2, 60.0, 5, 50.0), "90");
        Participante dois = time(2, Map.of(1, 80.0, 5, 50.0), "120");
        List<Participante> times = List.of(um, dois);
        Map<Integer, Set<Long>> escalados = todosEscalaram(times);

        Confronto porPontos = unico(times, Set.of(5), escalados, List.of(PONTOS_TEMPORADA, PATRIMONIO));
        assertThat(porPontos.vencedor().participante()).isEqualTo(um);
        assertThat(porPontos.motivo()).isEqualTo(Motivo.DESEMPATE);
        assertThat(porPontos.criterio()).isEqualTo(PONTOS_TEMPORADA);

        Confronto porPatrimonio = unico(times, Set.of(5), escalados, List.of(PATRIMONIO));
        assertThat(porPatrimonio.vencedor().participante()).isEqualTo(dois);
        assertThat(porPatrimonio.criterio()).isEqualTo(PATRIMONIO);

        Confronto porPico = unico(times, Set.of(5), escalados, List.of(MAIOR_PONTUACAO));
        assertThat(porPico.vencedor().participante()).isEqualTo(dois);
    }

    @Test
    void empateEmTudoPassaOMelhorCabecaDeChave() {
        // Nenhum dos dois escalou: 0 a 0 e tudo igual. A vaga 1 tem a semente 2; a vaga 2, a semente 1.
        Participante a = time(1, Map.of());
        Participante b = time(2, Map.of());
        List<Vaga> vagas = List.of(new Vaga(1, 2, a), new Vaga(2, 1, b));

        Confronto confronto = CalculadoraMataMata.fases(vagas, 5, PADRAO, Set.of(5), Map.of()).getFirst()
                .confrontos().getFirst();

        assertThat(confronto.vencedor().participante()).isEqualTo(b);
        assertThat(confronto.motivo()).isEqualTo(Motivo.CABECA_DE_CHAVE);
    }

    @Test
    void chaveamentoPorRankingCruzaOsMelhoresSoNaFinal() {
        assertThat(CalculadoraMataMata.sementesPorPosicao(4)).containsExactly(1, 4, 2, 3);
        assertThat(CalculadoraMataMata.sementesPorPosicao(8)).containsExactly(1, 8, 4, 5, 2, 7, 3, 6);
        assertThat(CalculadoraMataMata.sementesPorPosicao(32)).hasSize(32).doesNotHaveDuplicates();

        // Classificação até a rodada 2: pontos e, empatando, o desempate do mata-mata (patrimônio).
        List<Participante> times = List.of(time(1, Map.of(1, 10.0, 2, 10.0), "100"),
                time(2, Map.of(1, 30.0), "100"), time(3, Map.of(1, 20.0), "150"), time(4, Map.of(1, 20.0), "90"));
        assertThat(CalculadoraMataMata.classificar(times, 2, List.of(PATRIMONIO)))
                .extracting(Participante::usuarioId).containsExactly(2L, 3L, 1L, 4L);
    }

    private static Confronto unico(List<Participante> times, Set<Integer> consolidadas,
            Map<Integer, Set<Long>> escalados, List<CriterioMataMata> desempate) {
        return CalculadoraMataMata.fases(vagas(times), 5, desempate, consolidadas, escalados).getFirst().confrontos()
                .getFirst();
    }

    /** Vagas na ordem da lista, com a semente igual à posição. */
    private static List<Vaga> vagas(List<Participante> times) {
        List<Vaga> vagas = new ArrayList<>();
        for (int i = 0; i < times.size(); i++) {
            vagas.add(new Vaga(i + 1, i + 1, times.get(i)));
        }
        return vagas;
    }

    private static Map<Integer, Set<Long>> todosEscalaram(List<Participante> times) {
        Map<Integer, Set<Long>> escalados = new HashMap<>();
        Set<Long> ids = Set.copyOf(times.stream().map(Participante::timeId).toList());
        for (int rodada = 1; rodada <= 38; rodada++) {
            escalados.put(rodada, ids);
        }
        return escalados;
    }

    private static List<Long> vencedores(Fase fase) {
        return fase.confrontos().stream().map(c -> c.vencedor().participante().usuarioId()).toList();
    }

    private static Participante time(long id, Map<Integer, Double> pontos) {
        return time(id, pontos, "100");
    }

    /** Pontos por rodada; o patrimônio, o mesmo em todas. */
    private static Participante time(long id, Map<Integer, Double> pontos, String patrimonio) {
        TreeMap<Integer, Resultado> resultados = new TreeMap<>();
        pontos.forEach((rodada, p) -> resultados.put(rodada,
                new Resultado(BigDecimal.valueOf(p), new BigDecimal(patrimonio))));
        return new Participante(id, "Time " + id, id, "Time " + id, INICIAL, resultados);
    }
}
