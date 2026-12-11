package com.fantasygoalfather.pontuacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.pontuacao.AmostraCartola2026.AtletaEscalado;
import com.fantasygoalfather.pontuacao.AmostraCartola2026.LinhaScout;
import com.fantasygoalfather.pontuacao.AmostraCartola2026.TimeNaRodada;
import com.fantasygoalfather.regras.PartidaForaDaJanela;
import com.fantasygoalfather.regras.RegrasDtos.AtualizarConfigRequest;
import com.fantasygoalfather.regras.RegrasDtos.AtualizarScoutRequest;
import com.fantasygoalfather.regras.RegrasService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regressão contra o Cartola 2026: com os pesos do seed (lidos do banco), o motor reproduz a pontuação oficial
 * de todos os atletas, técnicos e times da amostra ({@link AmostraCartola2026}). Também mostra que editar a
 * tabela de regras muda o resultado sem mudar código.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class RegressaoCartola2026Tests {

    private static final BigDecimal TOLERANCIA = new BigDecimal("0.01");

    private static List<LinhaScout> scouts;
    private static Set<String> foraDaJanela;
    private static List<TimeNaRodada> times;

    @Autowired
    private PontuacaoService pontuacao;

    @Autowired
    private RegrasService regras;

    @BeforeAll
    static void lerAmostra() {
        scouts = AmostraCartola2026.scouts();
        foraDaJanela = AmostraCartola2026.clubesComPartidaForaDaJanela();
        times = AmostraCartola2026.times();
    }

    @Test
    void reproduzAPontuacaoDeTodosOsAtletasETecnicosDaAmostra() {
        Map<String, BigDecimal> calculados = pontuarAmostra(pontuacao.calculadora(null));

        List<String> divergencias = new ArrayList<>();
        for (LinhaScout linha : scouts) {
            BigDecimal calculado = calculados.get(chave(linha));
            if (calculado.subtract(linha.pontuacaoOficial()).abs().compareTo(TOLERANCIA) > 0) {
                divergencias.add("rodada %d %s (%s): oficial %s, calculado %s".formatted(linha.rodada(),
                        linha.apelido(), linha.scouts().posicao(), linha.pontuacaoOficial(), calculado));
            }
        }
        assertThat(scouts).hasSize(1090);
        assertThat(foraDaJanela).as("a amostra cobre partida fora da janela").isNotEmpty();
        assertThat(scouts).as("a amostra cobre cartão recebido sem entrar em campo")
                .anySatisfy(l -> {
                    assertThat(l.scouts().entrouEmCampo()).isFalse();
                    assertThat(l.pontuacaoOficial()).isNegative();
                });
        assertThat(scouts).filteredOn(l -> l.scouts().posicao().equals(CalculadoraPontuacao.TECNICO)).hasSize(80);
        assertThat(divergencias).isEmpty();
    }

    @Test
    void reproduzAPontuacaoDosTimesComCapitao() {
        CalculadoraPontuacao calculadora = pontuacao.calculadora(null);
        assertThat(calculadora.regras().multiplicadorCapitao()).isEqualByComparingTo("1.5");
        Map<String, BigDecimal> calculados = pontuarAmostra(calculadora);

        List<String> divergencias = new ArrayList<>();
        for (TimeNaRodada time : times) {
            Map<Long, BigDecimal> titulares = pontosDosTitulares(time, calculados);
            time.atletas().stream()
                    .filter(a -> titulares.get(a.atletaId()).subtract(a.pontosOficiais()).abs()
                            .compareTo(TOLERANCIA) > 0)
                    .forEach(a -> divergencias.add("time %d rodada %d atleta %d: oficial %s, calculado %s"
                            .formatted(time.timeId(), time.rodada(), a.atletaId(), a.pontosOficiais(),
                                    titulares.get(a.atletaId()))));

            BigDecimal calculado = calculadora.pontosTime(titulares, time.capitaoId());
            if (calculado.subtract(time.pontosOficiais()).abs().compareTo(TOLERANCIA) > 0) {
                divergencias.add("time %d rodada %d: oficial %s, calculado %s".formatted(time.timeId(),
                        time.rodada(), time.pontosOficiais(), calculado));
            }
        }
        assertThat(times).hasSize(64);
        assertThat(divergencias).isEmpty();
    }

    @Test
    void capitaoQueNaoJogouNaoRendeBonus() {
        Map<String, BigDecimal> calculados = pontuarAmostra(pontuacao.calculadora(null));

        List<TimeNaRodada> capitaoSemJogo = times.stream()
                .filter(t -> !calculados.containsKey(AmostraCartola2026.chave(t.rodada(), t.capitaoId())))
                .toList();
        assertThat(capitaoSemJogo).as("a amostra cobre capitão que não jogou").isNotEmpty();
        for (TimeNaRodada time : capitaoSemJogo) {
            BigDecimal soma = pontosDosTitulares(time, calculados).values().stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(time.pontosOficiais()).isCloseTo(soma, within(TOLERANCIA));
        }
    }

    @Test
    void mudarOPesoNaTabelaMudaAPontuacaoSemMudarCodigo() {
        LinhaScout artilheiro = scouts.stream().filter(l -> l.scouts().quantidade("G") > 0)
                .filter(l -> !foraDaJanela.contains(AmostraCartola2026.chave(l.rodada(), l.clubeId())))
                .findFirst().orElseThrow();
        BigDecimal antes = pontuacao.calculadora(null).pontosAtleta(artilheiro.scouts());

        regras.atualizarScout(null, "G", new AtualizarScoutRequest("Gol", new BigDecimal("10.00"),
                List.of("GOL", "LAT", "ZAG", "MEI", "ATA")));

        BigDecimal depois = pontuacao.calculadora(null).pontosAtleta(artilheiro.scouts());
        BigDecimal gols = BigDecimal.valueOf(artilheiro.scouts().quantidade("G"));
        assertThat(depois).isEqualByComparingTo(antes.add(new BigDecimal("2").multiply(gols)));
    }

    @Test
    void mudarOMultiplicadorDoCapitaoNaTabelaMudaAPontuacaoDoTime() {
        Map<String, BigDecimal> calculados = pontuarAmostra(pontuacao.calculadora(null));
        TimeNaRodada time = times.getFirst();
        Map<Long, BigDecimal> titulares = pontosDosTitulares(time, calculados);
        BigDecimal antes = pontuacao.calculadora(null).pontosTime(titulares, time.capitaoId());

        regras.atualizarConfig(null, new AtualizarConfigRequest(new BigDecimal("2.00"), new BigDecimal("100.00"), 1,
                1, PartidaForaDaJanela.INVALIDA, false, null, null, null, null));

        BigDecimal depois = pontuacao.calculadora(null).pontosTime(titulares, time.capitaoId());
        BigDecimal metadeDoCapitao = titulares.get(time.capitaoId()).multiply(new BigDecimal("0.5"));
        assertThat(depois).isEqualByComparingTo(antes.add(metadeDoCapitao));
    }

    /** Pontos de cada atleta e técnico da amostra, por "rodada:atleta". */
    private static Map<String, BigDecimal> pontuarAmostra(CalculadoraPontuacao calculadora) {
        Map<String, List<LinhaScout>> porClube = scouts.stream().collect(Collectors.groupingBy(
                l -> AmostraCartola2026.chave(l.rodada(), l.clubeId()), LinkedHashMap::new, Collectors.toList()));
        Map<String, BigDecimal> pontos = new HashMap<>();
        porClube.forEach((rodadaClube, linhas) -> {
            int rodada = linhas.getFirst().rodada();
            List<ScoutsAtleta> atletas = linhas.stream().map(LinhaScout::scouts).toList();
            calculadora.pontuarClube(atletas, !foraDaJanela.contains(rodadaClube))
                    .forEach((atletaId, valor) -> pontos.put(AmostraCartola2026.chave(rodada, atletaId), valor));
        });
        return pontos;
    }

    /** Titulares do time com os pontos calculados; quem não aparece nos scouts da rodada não jogou e vale 0. */
    private static Map<Long, BigDecimal> pontosDosTitulares(TimeNaRodada time, Map<String, BigDecimal> calculados) {
        Map<Long, BigDecimal> titulares = new LinkedHashMap<>();
        for (AtletaEscalado atleta : time.atletas()) {
            titulares.put(atleta.atletaId(), calculados.getOrDefault(
                    AmostraCartola2026.chave(time.rodada(), atleta.atletaId()), BigDecimal.ZERO));
        }
        return titulares;
    }

    private static String chave(LinhaScout linha) {
        return AmostraCartola2026.chave(linha.rodada(), linha.scouts().atletaId());
    }
}
