package com.fantasygoalfather.pontuacao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Amostra versionada do Cartola 2026 em {@code src/test/resources/cartola-2026/}, extraída de
 * {@code data/cartola/2026/} (rodadas 21, 25, 34 e 37, que têm partidas fora da janela, defesa e pênalti perdido,
 * cartões recebidos no banco e capitão que não jogou):
 *
 * <ul>
 * <li>{@code scouts_por_rodada.csv}: scouts e pontuação oficial de cada atleta e técnico (de
 * {@code atletas/pontuados/{rodada}});</li>
 * <li>{@code partidas.csv}: partidas da rodada e se foram válidas (dentro da janela);</li>
 * <li>{@code times_por_rodada.json}: escalação, capitão e pontuação oficial de times do grupo (de
 * {@code time/id/{id}/{rodada}}).</li>
 * </ul>
 *
 * Por que não as rodadas 1 a 16: nelas o Cartola corrigiu scouts depois de consolidar a rodada. O arquivo de
 * {@code atletas/pontuados} traz o valor corrigido e o de {@code time/id} o consolidado (ex.: técnicos com
 * centésimos diferentes), e atletas que depois saíram do clube (clube "Outros") somem de {@code pontuados}.
 * Da rodada 17 em diante as duas fontes batem.
 */
final class AmostraCartola2026 {

    private static final String PASTA = "/cartola-2026/";

    /** {@code posicao_id} do Cartola → código da posição no sistema. */
    private static final Map<Integer, String> POSICOES = Map.of(
            1, "GOL", 2, "LAT", 3, "ZAG", 4, "MEI", 5, "ATA", 6, "TEC");

    /** Colunas da planilha de scouts que não são scouts. */
    private static final Set<String> COLUNAS_FIXAS = Set.of(
            "rodada", "atleta_id", "apelido", "clube_id", "posicao_id", "pontuacao", "entrou_em_campo");

    private AmostraCartola2026() {
    }

    /** Uma linha de {@code scouts_por_rodada.csv}. */
    record LinhaScout(int rodada, long clubeId, String apelido, BigDecimal pontuacaoOficial, ScoutsAtleta scouts) {
    }

    record AtletaEscalado(long atletaId, String posicao, long clubeId, BigDecimal pontosOficiais) {
    }

    /** Um time numa rodada, de {@code time/id/{id}/{rodada}}. */
    record TimeNaRodada(long timeId, int rodada, BigDecimal pontosOficiais, Long capitaoId,
            List<AtletaEscalado> atletas) {
    }

    static String posicao(int posicaoId) {
        return POSICOES.get(posicaoId);
    }

    static List<LinhaScout> scouts() {
        List<String> linhas = linhas("scouts_por_rodada.csv");
        List<String> cabecalho = Arrays.asList(linhas.getFirst().split(","));
        List<LinhaScout> resultado = new ArrayList<>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] valores = linha.split(",", -1);
            Map<String, String> campos = new HashMap<>();
            for (int i = 0; i < cabecalho.size(); i++) {
                campos.put(cabecalho.get(i), valores[i]);
            }
            Map<String, Integer> scouts = new LinkedHashMap<>();
            cabecalho.stream().filter(c -> !COLUNAS_FIXAS.contains(c))
                    .forEach(c -> scouts.put(c, Integer.parseInt(campos.get(c))));
            ScoutsAtleta atleta = new ScoutsAtleta(Long.parseLong(campos.get("atleta_id")),
                    posicao(Integer.parseInt(campos.get("posicao_id"))), scouts,
                    Boolean.parseBoolean(campos.get("entrou_em_campo")));
            resultado.add(new LinhaScout(Integer.parseInt(campos.get("rodada")),
                    Long.parseLong(campos.get("clube_id")), campos.get("apelido"),
                    new BigDecimal(campos.get("pontuacao")), atleta));
        }
        return resultado;
    }

    /** Pares "rodada:clube" cuja partida foi disputada fora da janela da rodada ({@code valida = False}). */
    static Set<String> clubesComPartidaForaDaJanela() {
        List<String> linhas = linhas("partidas.csv");
        List<String> cabecalho = Arrays.asList(linhas.getFirst().split(","));
        int rodada = cabecalho.indexOf("rodada");
        int casa = cabecalho.indexOf("clube_casa_id");
        int visitante = cabecalho.indexOf("clube_visitante_id");
        int valida = cabecalho.indexOf("valida");
        Set<String> foraDaJanela = new HashSet<>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] v = linha.split(",", -1);
            if (!Boolean.parseBoolean(v[valida])) {
                foraDaJanela.add(chave(Integer.parseInt(v[rodada]), Long.parseLong(v[casa])));
                foraDaJanela.add(chave(Integer.parseInt(v[rodada]), Long.parseLong(v[visitante])));
            }
        }
        return foraDaJanela;
    }

    static List<TimeNaRodada> times() {
        try (InputStream in = abrir("times_por_rodada.json")) {
            List<TimeNaRodada> times = new ArrayList<>();
            for (JsonNode t : new ObjectMapper().readTree(in)) {
                List<AtletaEscalado> atletas = new ArrayList<>();
                for (JsonNode a : t.get("atletas")) {
                    atletas.add(new AtletaEscalado(a.get("atleta_id").asLong(), posicao(a.get("posicao_id").asInt()),
                            a.get("clube_id").asLong(), a.get("pontos_num").decimalValue()));
                }
                JsonNode capitao = t.get("capitao_id");
                times.add(new TimeNaRodada(t.get("time_id").asLong(), t.get("rodada").asInt(),
                        t.get("pontos").decimalValue(), capitao.isNull() ? null : capitao.asLong(), atletas));
            }
            return times;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String chave(int rodada, long id) {
        return rodada + ":" + id;
    }

    private static List<String> linhas(String arquivo) {
        try (InputStream in = abrir(arquivo)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static InputStream abrir(String arquivo) {
        InputStream in = AmostraCartola2026.class.getResourceAsStream(PASTA + arquivo);
        if (in == null) {
            throw new IllegalStateException("Amostra não encontrada: " + PASTA + arquivo);
        }
        return in;
    }
}
