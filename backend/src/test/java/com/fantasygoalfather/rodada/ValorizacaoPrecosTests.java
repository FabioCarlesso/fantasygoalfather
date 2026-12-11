package com.fantasygoalfather.rodada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
import com.fantasygoalfather.catalogo.PosicaoRepository;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.Usuario;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fantasygoalfather.escalacao.CicloTimesEscalacao;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Valorização de preços (#23) contra um Postgres real: quem varia e quanto, a repetição com pontos corrigidos, a
 * média móvel e o patrimônio dos times rodada a rodada. Parâmetros fixos (k 0,20 e limiar 0,50), para os números
 * não dependerem da calibração.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ValorizacaoPrecosTests {

    @Autowired
    private ValorizacaoPrecos valorizacao;

    @Autowired
    private CicloTimesEscalacao times;

    @Autowired
    private CicloRepositorio ciclo;

    @Autowired
    private TransactionTemplate transacao;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TemporadaRepository temporadas;

    @Autowired
    private RodadaRepository rodadas;

    @Autowired
    private ClubeRepository clubes;

    @Autowired
    private AtletaRepository atletas;

    @Autowired
    private PosicaoRepository posicoes;

    @Autowired
    private UsuarioRepository usuarios;

    private Temporada temporada;
    private Clube casa;
    private Clube visitante;
    private final List<Rodada> todas = new ArrayList<>();

    @BeforeEach
    void cenario() {
        limpar();
        temporada = temporadas.findByAtualTrue().orElseThrow();
        jdbc.update("""
                UPDATE config_jogo SET valorizacao_k = 0.20, valorizacao_limiar = 0.50, valorizacao_rodadas_iniciais = 3,
                    valorizacao_janela_media = 3, valorizacao_peso_media = 0.5, valorizacao_variacao_maxima = 4,
                    valorizacao_preco_minimo = 1
                WHERE temporada_id = ?
                """, temporada.getId());
        casa = clubes.save(new Clube("Flamengo", "FLA", null));
        visitante = clubes.save(new Clube("Palmeiras", "PAL", null));
        todas.clear();
        for (int numero = 1; numero <= 7; numero++) {
            todas.add(rodadas.save(new Rodada(temporada, numero, StatusRodada.ABERTO, null)));
            jdbc.update("INSERT INTO partida (rodada_id, clube_casa_id, clube_visitante_id) VALUES (?, ?, ?)",
                    r(numero).getId(), casa.getId(), visitante.getId());
        }
    }

    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE time_rodada, escalacao_atleta, escalacao, time, atleta_rodada, partida, atleta, rodada,"
                + " clube CASCADE");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@valorizacao.test'");
        jdbc.update("""
                UPDATE config_jogo SET valorizacao_k = DEFAULT, valorizacao_limiar = DEFAULT,
                    valorizacao_rodadas_iniciais = DEFAULT, valorizacao_janela_media = DEFAULT,
                    valorizacao_peso_media = DEFAULT, valorizacao_variacao_maxima = DEFAULT,
                    valorizacao_preco_minimo = DEFAULT
                """);
    }

    @Test
    void soQuemJogouVariaEAVariacaoEhADiferencaDePreco() {
        Atleta craque = atleta("Craque", "ATA", "10.00");
        Atleta mal = atleta("Mal", "MEI", "10.00");
        Atleta noBanco = atleta("No banco", "ZAG", "10.00");
        Atleta fora = atleta("Fora", "LAT", "10.00");
        Atleta tecnico = atleta("Técnico", "TEC", "8.00");
        Atleta piso = atleta("Piso", "GOL", "1.20");
        Atleta estouro = atleta("Estouro", "ATA", "5.00");
        pontuar(1, craque, "8.00", true);
        pontuar(1, mal, "-3.00", true);
        // Cartão no banco: pontua, mas não jogou.
        pontuar(1, noBanco, "-1.00", false);
        pontuar(1, tecnico, "6.00", true);
        pontuar(1, piso, "-4.00", true);
        pontuar(1, estouro, "40.00", true);
        // Novo: jogou, mas não estava no mercado da rodada 1. Entra pela faixa da posição, sem variar.
        Atleta novo = atleta("Novo", "ATA", null);
        pontuar(1, novo, "12.00", true);

        valorizar(1);

        assertMercado(2, craque, "10.60", "0.60");
        assertMercado(2, mal, "8.40", "-1.60");
        assertMercado(2, noBanco, "10.00", "0.00");
        assertMercado(2, fora, "10.00", "0.00");
        assertMercado(2, tecnico, "8.40", "0.40");
        assertMercado(2, piso, "1.00", "-0.20");
        assertMercado(2, estouro, "9.00", "4.00");
        assertMercado(2, novo, "3.12", "0.00");
        assertThat(variacoesErradas(2)).isZero();
    }

    @Test
    void refazComPontosCorrigidosInclusiveDeQuemDeixouDeTerJogado() {
        Atleta corrigido = atleta("Corrigido", "ATA", "10.00");
        Atleta anulado = atleta("Anulado", "MEI", "10.00");
        Atleta apagado = atleta("Apagado", "ZAG", "10.00");
        Atleta incluido = atleta("Incluído", "LAT", "10.00");
        pontuar(1, corrigido, "8.00", true);
        pontuar(1, anulado, "8.00", true);
        pontuar(1, apagado, "8.00", true);
        valorizar(1);
        valorizar(1);
        for (Atleta atleta : List.of(corrigido, anulado, apagado)) {
            assertMercado(2, atleta, "10.60", "0.60");
        }

        pontuar(1, corrigido, "4.00", true);
        pontuar(1, anulado, "0.00", false);
        jdbc.update("DELETE FROM pontuacao_atleta_rodada WHERE atleta_id = ?", apagado.getId());
        pontuar(1, incluido, "6.00", true);
        valorizar(1);

        assertMercado(2, corrigido, "9.80", "-0.20");
        assertMercado(2, anulado, "10.00", "0.00");
        assertMercado(2, apagado, "10.00", "0.00");
        assertMercado(2, incluido, "10.20", "0.20");
    }

    @Test
    void mediaMovelUsaOsUltimosJogosDaTemporadaEPulaAsRodadasSemJogar() {
        Atleta regular = atleta("Regular", "ATA", "10.00");
        Atleta estreante = atleta("Estreante", "ATA", "10.00");
        // A média do Cartola 2026 na linha da rodada 1 não entra na conta.
        jdbc.update("UPDATE atleta_rodada SET media = 15, jogos = 30");
        pontuar(1, regular, "30.00", true); // fora da janela de 3 jogos
        pontuar(2, regular, "6.00", true);
        pontuar(3, regular, "9.00", true);
        pontuar(4, regular, "-5.00", false); // não jogou: não conta na média
        pontuar(5, regular, "3.00", true);
        pontuar(6, regular, "8.00", true);
        pontuar(6, estreante, "8.00", true);
        for (int numero = 2; numero <= 7; numero++) {
            preco(numero, regular, "10.00");
            preco(numero, estreante, "10.00");
        }

        valorizacao.valorizar(r(6), r(7));

        // (6 + 9 + 3) ÷ 3 = 6; referência 0,5 × 6 + 0,5 × 5 = 5,50. O estreante compara com 0,5 × 10 = 5.
        assertMercado(7, regular, "10.50", "0.50");
        assertMercado(7, estreante, "10.60", "0.60");

        // Parâmetros da temporada valem na hora: sem média móvel.
        jdbc.update("UPDATE config_jogo SET valorizacao_peso_media = 0 WHERE temporada_id = ?", temporada.getId());
        valorizacao.valorizar(r(6), r(7));
        assertMercado(7, regular, "10.60", "0.60");
    }

    @Test
    @WithMockUser
    void mercadoMostraAVariacao() throws Exception {
        pontuar(1, atleta("Sobe", "ATA", "10.00"), "8.00", true);
        pontuar(1, atleta("Desce", "MEI", "10.00"), "-3.00", true);
        valorizar(1);

        mvc.perform(get("/api/mercado").param("rodada", "2").param("sort", "variacao,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].apelido").value("Sobe"))
                .andExpect(jsonPath("$.content[0].preco").value(10.6))
                .andExpect(jsonPath("$.content[0].variacao").value(0.6))
                .andExpect(jsonPath("$.content[1].apelido").value("Desce"))
                .andExpect(jsonPath("$.content[1].preco").value(8.4))
                .andExpect(jsonPath("$.content[1].variacao").value(-1.6));
    }

    @Test
    void patrimonioBateComPrecosMaisSaldoEmTodasAsRodadas() {
        List<Atleta> elenco = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            elenco.add(atleta("Atleta " + i, i == 11 ? "TEC" : "MEI", "6." + (10 + i)));
        }
        long parado = time("parado@valorizacao.test");
        long trocador = time("trocador@valorizacao.test");
        escalar(parado, 1, elenco.subList(0, 8), elenco.getFirst());
        BigDecimal saldoParado = saldo(parado, 1, new BigDecimal("100.00"));
        Random sorteio = new Random(23);

        for (int numero = 1; numero <= 6; numero++) {
            // O trocador muda de time toda rodada.
            escalar(trocador, numero, elenco.subList(numero % 4, numero % 4 + 8), elenco.get(numero % 4));
            for (Atleta atleta : elenco) {
                pontuar(numero, atleta, BigDecimal.valueOf(sorteio.nextInt(-500, 2000), 2).toPlainString(),
                        sorteio.nextInt(4) > 0);
            }
            consolidarEAbrir(numero);
            conferirPatrimonio(parado, numero);
            conferirPatrimonio(trocador, numero);
            // Escalação repetida: o saldo (o que não está em atletas) nunca muda.
            assertThat(saldo(parado, numero + 1, patrimonio(parado, numero))).isEqualByComparingTo(saldoParado);

            // Scouts corrigidos com o mercado da seguinte já aberto: preços e patrimônio refeitos.
            pontuar(numero, elenco.get(5), "15.00", true);
            pontuar(numero, elenco.get(6), "0.00", false);
            valorizar(numero);
            times.abrirRodada(r(numero + 1));
            conferirPatrimonio(parado, numero);
            conferirPatrimonio(trocador, numero);
            assertThat(saldo(parado, numero + 1, patrimonio(parado, numero))).isEqualByComparingTo(saldoParado);
            // Descarta a cópia do trocador, que escala de novo (escalacao_atleta cai junto).
            jdbc.update("DELETE FROM escalacao WHERE time_id = ? AND rodada_id = ?", trocador, r(numero + 1).getId());
        }
        // Os preços se mexeram de verdade.
        assertThat(patrimonio(parado, 6)).isNotEqualByComparingTo("100.00");
    }

    @Test
    void escalacaoSalvaAntesDosPrecosDaRodadaNaoContaAVariacaoDuasVezes() {
        Atleta craque = atleta("Craque", "ATA", "10.00");
        long time = time("ana@valorizacao.test");
        escalar(time, 1, List.of(craque), craque);
        pontuar(1, craque, "8.00", true);
        // Rodada 1 consolidada e a 2 ainda sem preços: a Ana paga o da rodada 1.
        times.consolidar(r(1));
        mudarStatus(1, StatusRodada.CONSOLIDADA);
        escalar(time, 2, List.of(craque), craque);

        valorizar(1);
        times.abrirRodada(r(2));

        assertThat(patrimonio(time, 1)).isEqualByComparingTo("100.60");
        assertThat(saldo(time, 2, patrimonio(time, 1))).isEqualByComparingTo("90.00");

        // Rodada 2 sem jogar: o patrimônio não muda.
        consolidarEAbrir(2);
        assertThat(patrimonio(time, 2)).isEqualByComparingTo("100.60");
    }

    // ---------------------------------------------------------------- apoio

    /** Passos do ciclo: pontos, consolidação dos times, preços, valorização e abertura da seguinte. */
    private void consolidarEAbrir(int numero) {
        ciclo.gravarPontosNoMercado(r(numero).getId());
        times.consolidar(r(numero));
        mudarStatus(numero, StatusRodada.CONSOLIDADA);
        valorizar(numero);
        times.abrirRodada(r(numero + 1));
        assertThat(variacoesErradas(numero + 1)).isZero();
    }

    private void valorizar(int numero) {
        transacao.executeWithoutResult(s -> {
            ciclo.criarPrecos(ciclo.rodada(temporada.getId(), numero).orElseThrow(),
                    ciclo.rodada(temporada.getId(), numero + 1).orElseThrow());
            valorizacao.valorizar(r(numero), r(numero + 1));
        });
    }

    /** Patrimônio depois da rodada = Σ preços atuais dos escalados + saldo (patrimônio de antes − custo). */
    private void conferirPatrimonio(long time, int numero) {
        BigDecimal antes = numero == 1 ? new BigDecimal("100.00") : patrimonio(time, numero - 1);
        BigDecimal precos = jdbc.queryForObject("""
                SELECT SUM(ar.preco) FROM escalacao e JOIN escalacao_atleta ea ON ea.escalacao_id = e.id
                JOIN atleta_rodada ar ON ar.atleta_id = ea.atleta_id AND ar.rodada_id = ?
                WHERE e.time_id = ? AND e.rodada_id = ?
                """, BigDecimal.class, r(numero + 1).getId(), time, r(numero).getId());
        assertThat(patrimonio(time, numero)).as("time %s, rodada %s", time, numero)
                .isEqualByComparingTo(saldo(time, numero, antes).add(precos));
    }

    private BigDecimal saldo(long time, int numero, BigDecimal patrimonioAntes) {
        return patrimonioAntes.subtract(jdbc.queryForObject("""
                SELECT SUM(ea.preco_compra) FROM escalacao e JOIN escalacao_atleta ea ON ea.escalacao_id = e.id
                WHERE e.time_id = ? AND e.rodada_id = ?
                """, BigDecimal.class, time, r(numero).getId()));
    }

    private BigDecimal patrimonio(long time, int numero) {
        return jdbc.queryForObject("SELECT patrimonio FROM time_rodada WHERE time_id = ? AND rodada_id = ?",
                BigDecimal.class, time, r(numero).getId());
    }

    /** Linhas da rodada em que a variação não é o preço menos o da rodada anterior. */
    private Integer variacoesErradas(int numero) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM atleta_rodada atual
                JOIN atleta_rodada anterior ON anterior.atleta_id = atual.atleta_id AND anterior.rodada_id = ?
                WHERE atual.rodada_id = ? AND atual.variacao <> atual.preco - anterior.preco
                """, Integer.class, r(numero - 1).getId(), r(numero).getId());
    }

    private void assertMercado(int numero, Atleta atleta, String preco, String variacao) {
        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT preco, variacao FROM atleta_rodada WHERE rodada_id = ? AND atleta_id = ?", r(numero).getId(),
                atleta.getId());
        assertThat(linha).as(atleta.getApelido()).containsEntry("preco", new BigDecimal(preco))
                .containsEntry("variacao", new BigDecimal(variacao));
    }

    private Rodada r(int numero) {
        return todas.get(numero - 1);
    }

    private void mudarStatus(int numero, StatusRodada status) {
        jdbc.update("UPDATE rodada SET status = ? WHERE id = ?", status.name(), r(numero).getId());
    }

    /** Atleta com preço na rodada 1 (nulo: sem preço). */
    private Atleta atleta(String apelido, String posicao, String preco) {
        Atleta atleta = atletas.save(new Atleta(apelido, apelido, posicoes.findByCodigo(posicao).orElseThrow(), casa,
                StatusAtleta.PROVAVEL));
        if (preco != null) {
            preco(1, atleta, preco);
        }
        return atleta;
    }

    private void preco(int numero, Atleta atleta, String preco) {
        jdbc.update("INSERT INTO atleta_rodada (atleta_id, rodada_id, preco) VALUES (?, ?, ?)", atleta.getId(),
                r(numero).getId(), new BigDecimal(preco));
    }

    private void pontuar(int numero, Atleta atleta, String pontos, boolean jogou) {
        jdbc.update("""
                INSERT INTO pontuacao_atleta_rodada (rodada_id, atleta_id, partida_id, clube_id, pontos, jogou, parcial,
                    atualizado_em)
                SELECT p.rodada_id, ?, p.id, p.clube_casa_id, ?, ?, FALSE, now() FROM partida p WHERE p.rodada_id = ?
                ON CONFLICT (rodada_id, atleta_id) DO UPDATE SET pontos = EXCLUDED.pontos, jogou = EXCLUDED.jogou
                """, atleta.getId(), new BigDecimal(pontos), jogou, r(numero).getId());
    }

    private long time(String email) {
        Usuario usuario = usuarios.save(Usuario.doGoogle(email, email, null, Papel.USER));
        return jdbc.queryForObject("INSERT INTO time (usuario_id, nome, criado_em) VALUES (?, ?, now()) RETURNING id",
                Long.class, usuario.getId(), email);
    }

    /** Escala ao preço do mercado da rodada ou, se ela ainda não tem preços, da anterior (como a API). */
    private void escalar(long time, int numero, List<Atleta> escolhidos, Atleta capitao) {
        Long id = jdbc.queryForObject("""
                INSERT INTO escalacao (time_id, rodada_id, esquema_id, capitao_id, atualizada_em)
                VALUES (?, ?, (SELECT MIN(id) FROM esquema), ?, ?) RETURNING id
                """, Long.class, time, r(numero).getId(), capitao.getId(), OffsetDateTime.now());
        for (Atleta atleta : escolhidos) {
            jdbc.update("""
                    INSERT INTO escalacao_atleta (escalacao_id, atleta_id, preco_compra)
                    SELECT ?, ar.atleta_id, ar.preco FROM atleta_rodada ar JOIN rodada r ON r.id = ar.rodada_id
                    WHERE ar.atleta_id = ? AND r.numero <= ? ORDER BY r.numero DESC LIMIT 1
                    """, id, atleta.getId(), numero);
        }
    }
}
