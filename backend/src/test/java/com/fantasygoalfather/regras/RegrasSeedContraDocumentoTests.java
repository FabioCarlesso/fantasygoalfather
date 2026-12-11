package com.fantasygoalfather.regras;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.regras.RegrasDtos.EsquemaDto;
import com.fantasygoalfather.regras.RegrasDtos.RegrasDto;
import com.fantasygoalfather.regras.RegrasDtos.ScoutDto;
import com.fantasygoalfather.regras.RegrasDtos.ValorizacaoDto;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Confere os seeds das migrations contra as tabelas de docs/REGRAS.md (fonte da verdade das regras).
 * Se o documento mudar, este teste obriga a criar a migration correspondente, e vice-versa.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class RegrasSeedContraDocumentoTests {

    private static final Path REGRAS_MD = Path.of("..", "docs", "REGRAS.md");
    private static final List<String> JOGADORES = List.of("GOL", "LAT", "ZAG", "MEI", "ATA");
    private static final List<String> POSICOES = List.of("GOL", "LAT", "ZAG", "MEI", "ATA", "TEC");

    private static String documento;

    @Autowired
    private RegrasService regras;

    @BeforeAll
    static void lerDocumento() throws IOException {
        documento = Files.readString(REGRAS_MD);
    }

    @Test
    void pesosDosScoutsBatemComODocumento() {
        Map<String, ScoutDto> seed = regras.buscar(null).scouts().stream()
                .collect(Collectors.toMap(ScoutDto::codigo, Function.identity()));

        List<String[]> linhas = linhasDaTabela("## 3. Pontuação dos scouts");
        assertThat(linhas).hasSize(19);
        for (String[] c : linhas) {
            String codigo = c[0];
            ScoutDto scout = seed.get(codigo);
            assertThat(scout).as("scout %s", codigo).isNotNull();
            assertThat(scout.descricao()).as("descrição de %s", codigo).isEqualTo(c[1]);
            assertThat(scout.peso()).as("peso de %s", codigo).isEqualByComparingTo(numero(c[2]));
            List<String> posicoes = c[3].equals("todas") ? JOGADORES : Arrays.asList(c[3].split(",\\s*"));
            assertThat(scout.posicoes()).as("posições de %s", codigo).containsExactlyInAnyOrderElementsOf(posicoes);
        }
    }

    @Test
    void scoutDeVitoriaDoTecnicoBateComODocumento() {
        Matcher m = Pattern.compile("([+−-]\\s*\\d+,\\d+) se o clube venceu \\(scout V\\)").matcher(documento);
        assertThat(m.find()).as("regra do técnico no documento").isTrue();

        ScoutDto v = regras.buscar(null).scouts().stream().filter(s -> s.codigo().equals("V")).findFirst()
                .orElseThrow();
        assertThat(v.peso()).isEqualByComparingTo(numero(m.group(1)));
        assertThat(v.posicoes()).containsExactly("TEC");
    }

    @Test
    void temOs19ScoutsMaisAVitoriaDoTecnico() {
        assertThat(regras.buscar(null).scouts()).hasSize(20);
    }

    @Test
    void esquemasBatemComODocumento() {
        Map<String, Map<String, Integer>> seed = regras.buscar(null).esquemas().stream()
                .collect(Collectors.toMap(EsquemaDto::codigo, EsquemaDto::vagas));

        List<String[]> linhas = linhasDaTabela("### Esquemas");
        assertThat(linhas).hasSize(7);
        assertThat(seed).hasSize(7);
        for (String[] c : linhas) {
            Map<String, Integer> esperado = new LinkedHashMap<>();
            for (int i = 0; i < POSICOES.size(); i++) {
                esperado.put(POSICOES.get(i), Integer.parseInt(c[i + 1]));
            }
            assertThat(seed.get(c[0])).as("esquema %s", c[0]).isEqualTo(esperado);
        }
    }

    @Test
    void configuracaoSegueAsDecisoesDoGrupo() {
        RegrasDto atuais = regras.buscar(null);

        assertThat(atuais.temporada()).isEqualTo(2027);
        assertThat(atuais.config().multiplicadorCapitao()).isEqualByComparingTo("1.5");
        assertThat(atuais.config().cartoletasIniciais()).isEqualByComparingTo("100");
        assertThat(atuais.config().minutosMinimosSg()).isEqualTo(1);
        assertThat(atuais.config().minutosFechamentoMercado()).isEqualTo(1);
        assertThat(atuais.config().partidaForaDaJanela()).isEqualTo(PartidaForaDaJanela.INVALIDA);
        assertThat(atuais.config().bloquearIndisponivel()).isFalse();
        // Suspensão por cartões (decidido em 10/12/2026): 3 amarelos, como na Série A.
        assertThat(atuais.config().amarelosParaSuspensao()).isEqualTo(3);
        // Reservas por posição (#55): ligadas por padrão, como no Cartola 2026; o grupo confirma na #5.
        assertThat(atuais.config().reservas()).isTrue();
    }

    @Test
    void valorizacaoBateComODocumento() {
        ValorizacaoDto v = regras.buscar(null).config().valorizacao();
        Map<String, BigDecimal> seed = Map.of(
                "k", v.k(),
                "limiar", v.limiar(),
                "rodadasIniciais", BigDecimal.valueOf(v.rodadasIniciais()),
                "janelaMedia", BigDecimal.valueOf(v.janelaMedia()),
                "pesoMedia", v.pesoMedia(),
                "variacaoMaxima", v.variacaoMaxima(),
                "precoMinimo", v.precoMinimo());

        List<String[]> linhas = linhasDaTabela("### Parâmetros da valorização");
        assertThat(linhas).extracting(c -> c[0].replace("`", "")).containsExactlyInAnyOrderElementsOf(seed.keySet());
        for (String[] c : linhas) {
            assertThat(seed.get(c[0].replace("`", ""))).as("parâmetro %s", c[0])
                    .isEqualByComparingTo(numero(c[1].replace("C$", "")));
        }
    }

    /** Linhas de dados da primeira tabela Markdown depois do título, sem cabeçalho e separador. */
    private static List<String[]> linhasDaTabela(String titulo) {
        int inicio = documento.indexOf(titulo);
        assertThat(inicio).as("seção '%s' em REGRAS.md", titulo).isGreaterThanOrEqualTo(0);
        List<String> linhas = documento.substring(inicio).lines().dropWhile(l -> !l.startsWith("|"))
                .takeWhile(l -> l.startsWith("|")).toList();
        return linhas.stream().skip(2)
                .map(l -> Arrays.stream(l.substring(1, l.length() - 1).split("\\|")).map(String::trim)
                        .toArray(String[]::new))
                .toList();
    }

    /** "+8,0" / "−0,3" (sinal de menos tipográfico) → BigDecimal. */
    private static BigDecimal numero(String texto) {
        return new BigDecimal(texto.replace("−", "-").replace("+", "").replace(",", ".").replace(" ", ""));
    }
}
