package com.fantasygoalfather.rodada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.ingestao.ApiFootballFalso;
import com.fantasygoalfather.ingestao.SincronizacaoService;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService;
import com.fantasygoalfather.mercado.StatusAtletaService;
import com.fantasygoalfather.pontuacao.PontuacaoService;
import com.fantasygoalfather.rodada.CicloDtos.ResumoCicloDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Ciclo da rodada (#18) contra um Postgres real, com o relógio controlado e o transporte da API-Football trocado
 * pelas fixtures (sem rede). A tabela de 2024 é reescrita a cada passo do relógio: partidas que já terminaram
 * (início + 2 h) aparecem como FT, as outras como NS. As rodadas 2 a 4 são cópias da rodada 1, uma semana depois
 * cada, com IDs que não têm estatísticas na API falsa (respondem vazio).
 */
@SpringBootTest(properties = "app.ciclo.validade-status=0s")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiFootballFalso.Config.class, CicloRodadaTests.Config.class})
@ActiveProfiles("test")
class CicloRodadaTests {

    private static final Map<String, String> TABELA = Map.of("league", "71", "season", "2024");
    private static final Instant INICIO = Instant.parse("2024-04-10T12:00:00Z");
    private static final int RODADAS = 4;
    private static final long DESLOCAMENTO_ID = 100_000;

    // Partidas da rodada 1 de 2024 (fixtures reais do spike).
    private static final long INTER_BAHIA = 1180355;
    private static final long CRICIUMA_JUVENTUDE = 1180364;
    private static final long VITORIA_PALMEIRAS = 1180357;
    private static final long ATHLETICO_CUIABA = 1180362;
    // Atletas (IDs da API-Football) de Internacional x Bahia, todos com 1 amarelo.
    private static final String FERNANDO = "452";
    private static final String BUSTOS = "6080";
    private static final String MAURICIO = "106485";

    /** Relógio controlado e o gancho de times que registra as chamadas (e falha quando pedido). */
    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @Primary
        RelogioDeTeste relogioDeTeste() {
            return new RelogioDeTeste();
        }

        @Bean
        TimesDeTeste timesDeTeste(JdbcTemplate jdbc) {
            return new TimesDeTeste(jdbc);
        }
    }

    static class RelogioDeTeste extends Clock {

        private volatile Instant agora = INICIO;

        void ajustar(Instant instante) {
            agora = instante;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    /** {@link CicloTimes} falso: anota cada chamada com o que estava gravado naquele momento. */
    static class TimesDeTeste implements CicloTimes {

        private final JdbcTemplate jdbc;
        final List<String> chamadas = new ArrayList<>();
        final AtomicBoolean falharConsolidar = new AtomicBoolean();
        final AtomicBoolean falharAbrir = new AtomicBoolean();

        TimesDeTeste(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @Override
        public void consolidar(Rodada rodada) {
            Integer semPontos = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM atleta_rodada WHERE rodada_id = ? AND pontos IS NULL", Integer.class,
                    rodada.getId());
            chamadas.add("consolidar " + rodada.getNumero() + " sem-pontos=" + semPontos);
            if (falharConsolidar.getAndSet(false)) {
                throw new IllegalStateException("queda simulada na consolidação");
            }
        }

        @Override
        public void abrirRodada(Rodada rodada) {
            Integer precos = jdbc.queryForObject("SELECT COUNT(*) FROM atleta_rodada WHERE rodada_id = ?",
                    Integer.class, rodada.getId());
            chamadas.add("abrir " + rodada.getNumero() + " precos=" + precos);
            if (falharAbrir.getAndSet(false)) {
                throw new IllegalStateException("queda simulada na abertura");
            }
        }
    }

    @Autowired
    private CicloRodadaService ciclo;

    @Autowired
    private SincronizacaoService sincronizacao;

    @Autowired
    private IngestaoScoutsService ingestao;

    @Autowired
    private StatusAtletaService statusAtletas;

    @Autowired
    private PontuacaoService pontuacao;

    @Autowired
    private ApiFootballFalso api;

    @Autowired
    private RelogioDeTeste relogio;

    @Autowired
    private TimesDeTeste times;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MockMvc mvc;

    /** Status forçado por partida (ID da API): ex. "PST" (adiada). */
    private final Map<Long, String> statusForcado = new HashMap<>();
    /** Data remarcada por partida (ID da API). */
    private final Map<Long, Instant> dataForcada = new HashMap<>();

    @BeforeEach
    void temporada2024ComoAtual() {
        limpar();
        relogio.ajustar(INICIO);
        times.chamadas.clear();
        statusForcado.clear();
        dataForcada.clear();
        publicarTabela();
        api.responder("injuries", TABELA, """
                {"get":"injuries","parameters":{"league":"71","season":"2024"},"errors":[],"results":0,
                 "paging":{"current":1,"total":1},"response":[]}
                """);
        assertThat(sincronizacao.sincronizar().situacao()).isEqualTo(SincronizacaoService.Situacao.CONCLUIDA);
        jdbc.update("DELETE FROM api_cota");

        // O ciclo roda na temporada atual: 2024 passa a ser a atual, com as regras do seed.
        jdbc.update("UPDATE temporada SET atual = FALSE WHERE atual");
        jdbc.update("UPDATE temporada SET atual = TRUE WHERE ano = 2024");
        long t2024 = temporada2024();
        jdbc.update("""
                INSERT INTO config_jogo (temporada_id, multiplicador_capitao, cartoletas_iniciais, minutos_minimos_sg,
                    minutos_fechamento_mercado, partida_fora_janela, bloquear_indisponivel, amarelos_para_suspensao)
                VALUES (?, 1.5, 100, 1, 1, 'INVALIDA', FALSE, 3)
                """, t2024);
        jdbc.update("""
                INSERT INTO regra_scout (temporada_id, codigo, descricao, peso, posicoes_aplicaveis, ordem)
                SELECT ?, codigo, descricao, peso, posicoes_aplicaveis, ordem FROM regra_scout r
                JOIN temporada t ON t.id = r.temporada_id WHERE t.ano = 2027
                """, t2024);
        jdbc.update("INSERT INTO faixa_preco_inicial (temporada_id, posicao_id, preco) "
                + "SELECT ?, id, 4.00 FROM posicao", t2024);

        // Técnico do Internacional (técnicos não vêm na API) e os preços da rodada 1.
        jdbc.update("""
                INSERT INTO atleta (nome, apelido, posicao_id, clube_id, status)
                VALUES ('Eduardo Coudet', 'Coudet', 6, ?, 'PROVAVEL')
                """, clube("119"));
        jdbc.update("""
                INSERT INTO atleta_rodada (atleta_id, rodada_id, preco)
                SELECT a.id, ?, 5.00 FROM atleta a WHERE a.clube_id IS NOT NULL
                """, rodadaId(1));
    }

    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE atleta_rodada, partida, atleta, rodada, clube, mapeamento_externo, api_resposta, api_cota"
                + " CASCADE");
        jdbc.update("DELETE FROM time WHERE usuario_id IN (SELECT id FROM usuario WHERE email LIKE '%@ciclo-rodada.test')");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@ciclo-rodada.test'");
        jdbc.update("DELETE FROM config_jogo WHERE temporada_id IN (SELECT id FROM temporada WHERE ano = 2024)");
        jdbc.update("DELETE FROM regra_scout WHERE temporada_id IN (SELECT id FROM temporada WHERE ano = 2024)");
        jdbc.update("DELETE FROM faixa_preco_inicial WHERE temporada_id IN (SELECT id FROM temporada WHERE ano = 2024)");
        jdbc.update("DELETE FROM temporada WHERE ano = 2024");
        jdbc.update("UPDATE temporada SET atual = TRUE WHERE ano = 2027");
        jdbc.update("DELETE FROM alerta_enviado WHERE chave LIKE 'ciclo-atraso:%'");
        api.limpar();
    }

    @Test
    void umaRodadaDe2024PassaPorTodosOsEstadosSemIntervencao() {
        // Mercado aberto: nada a fazer antes do fechamento.
        assertThat(ciclo.avancar(true).status()).isEqualTo(StatusRodada.ABERTO);

        // 1 min antes do 1º jogo (13/04 21:30 UTC) o mercado fecha; o horário fica gravado.
        andar("2024-04-13T21:29:00Z");
        assertThat(ciclo.haTransicaoVencida()).isTrue();
        assertThat(ciclo.avancar(false).status()).isEqualTo(StatusRodada.FECHADO);
        assertThat(jdbc.queryForObject("SELECT fechamento_mercado FROM rodada WHERE id = ?", OffsetDateTime.class,
                rodadaId(1)).toInstant()).isEqualTo(Instant.parse("2024-04-13T21:29:00Z"));

        andar("2024-04-13T21:30:00Z");
        assertThat(ciclo.avancar(false).status()).isEqualTo(StatusRodada.EM_APURACAO);
        assertThat(ciclo.haTransicaoVencida()).isFalse();

        // Primeiros jogos terminaram: a apuração confere o status (1 requisição para a rodada), ingere os scouts
        // das duas partidas e calcula as parciais, sem consolidar.
        andar("2024-04-14T01:31:00Z");
        ResumoCicloDto parcial = ciclo.avancar(true);
        assertThat(parcial.status()).isEqualTo(StatusRodada.EM_APURACAO);
        assertThat(parcial.pendencias()).hasSize(8);
        assertThat(api.chamadas("fixtures", rodadaNaApi(1))).isEqualTo(1);
        assertThat(contar("pontuacao_atleta_rodada WHERE parcial")).isEqualTo(2 * 46 + 1);
        BigDecimal fernando = pontos(1, FERNANDO);
        BigDecimal esperado = pontuacao.calculadora(2024).pontosAtleta(scoutsDe(INTER_BAHIA, FERNANDO));
        assertThat(fernando).isEqualByComparingTo(esperado);

        // Todos os jogos terminaram: consolida e abre a rodada 2.
        andar("2024-04-15T01:31:00Z");
        ResumoCicloDto fim = ciclo.avancar(true);
        assertThat(fim.rodada()).isEqualTo(2);
        assertThat(fim.status()).isEqualTo(StatusRodada.ABERTO);
        assertThat(statusDa(1)).isEqualTo("CONSOLIDADA");
        assertThat(contar("pontuacao_atleta_rodada WHERE parcial")).isZero();
        assertThat(contar("atleta_rodada WHERE pontos IS NULL AND rodada_id = " + rodadaId(1))).isZero();

        // Os ganchos dos times viram os pontos já gravados e os preços da rodada 2 já criados.
        assertThat(times.chamadas).hasSize(2);
        assertThat(times.chamadas.get(0)).isEqualTo("consolidar 1 sem-pontos=0");
        assertThat(times.chamadas.get(1)).startsWith("abrir 2 precos=");
        assertThat(contar("ciclo_rodada WHERE aberta_em IS NOT NULL AND rodada_id = " + rodadaId(2))).isEqualTo(1);

        // Rodada 2: preços valorizados, média e jogos pelos pontos consolidados; os atletas criados pela ingestão
        // entram com a faixa da posição.
        // Fernando não estava no elenco sincronizado: foi criado pela ingestão e entra com a faixa (4,00).
        Map<String, Object> linhaFernando = mercado(2, FERNANDO);
        assertThat((BigDecimal) linhaFernando.get("preco")).isEqualByComparingTo("4.00");
        assertThat((BigDecimal) linhaFernando.get("variacao")).isEqualByComparingTo("0");
        assertThat((BigDecimal) linhaFernando.get("media")).isEqualByComparingTo(fernando);
        assertThat(linhaFernando.get("jogos")).isEqualTo(1);
        assertThat(contar("atleta_rodada WHERE rodada_id = " + rodadaId(1) + " AND preco = 4.00")).isZero();
        assertThat(contar("atleta_rodada WHERE rodada_id = " + rodadaId(2) + " AND preco = 4.00")).isPositive();
        // Quem já tinha preço e não jogou repete o da rodada 1; quem jogou varia exatamente a variação gravada.
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM atleta_rodada a2
                JOIN atleta_rodada a1 ON a1.atleta_id = a2.atleta_id AND a1.rodada_id = ?
                LEFT JOIN pontuacao_atleta_rodada p ON p.atleta_id = a1.atleta_id AND p.rodada_id = a1.rodada_id
                WHERE a2.rodada_id = ? AND (a2.variacao <> a2.preco - a1.preco
                    OR (a2.variacao <> 0 AND NOT COALESCE(p.jogou, FALSE)))
                """, Integer.class, rodadaId(1), rodadaId(2))).isZero();
        assertThat(contar("atleta_rodada WHERE variacao <> 0 AND rodada_id = " + rodadaId(2))).isPositive();
        // Reserva que não entrou: não conta jogo.
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM atleta_rodada ar
                JOIN participacao_partida pp ON pp.atleta_id = ar.atleta_id AND NOT pp.entrou_em_campo
                WHERE ar.rodada_id = ? AND ar.jogos > 0
                """, Integer.class, rodadaId(2))).isZero();

        // Técnico: Σ jogadores do clube ÷ 11 + V (o Internacional venceu por 2 x 1).
        BigDecimal somaInter = jdbc.queryForObject("""
                SELECT SUM(p.pontos) FROM pontuacao_atleta_rodada p JOIN posicao po
                     ON po.id = (SELECT posicao_id FROM atleta WHERE id = p.atleta_id)
                WHERE p.rodada_id = ? AND p.clube_id = ? AND po.codigo <> 'TEC'
                """, BigDecimal.class, rodadaId(1), clube("119"));
        BigDecimal tecnico = jdbc.queryForObject("""
                SELECT p.pontos FROM pontuacao_atleta_rodada p JOIN atleta a ON a.id = p.atleta_id
                WHERE p.rodada_id = ? AND a.apelido = 'Coudet'
                """, BigDecimal.class, rodadaId(1));
        assertThat(tecnico).isEqualByComparingTo(somaInter.divide(BigDecimal.valueOf(11), 2, RoundingMode.HALF_UP)
                .add(BigDecimal.ONE));
        Map<String, Object> linhaTecnico = jdbc.queryForMap("""
                SELECT ar.* FROM atleta_rodada ar JOIN atleta a ON a.id = ar.atleta_id
                WHERE ar.rodada_id = ? AND a.apelido = 'Coudet'
                """, rodadaId(2));
        BigDecimal variacaoTecnico = new BigDecimal("0.22")
                .multiply(tecnico.subtract(new BigDecimal("0.52").multiply(new BigDecimal("5.00"))))
                .setScale(2, RoundingMode.HALF_UP);
        assertThat(variacaoTecnico).isNotZero();
        assertThat((BigDecimal) linhaTecnico.get("variacao")).isEqualByComparingTo(variacaoTecnico);
        assertThat((BigDecimal) linhaTecnico.get("preco"))
                .isEqualByComparingTo(new BigDecimal("5.00").add(variacaoTecnico));
        assertThat((BigDecimal) linhaTecnico.get("media")).isEqualByComparingTo(tecnico);
        assertThat(linhaTecnico.get("jogos")).isEqualTo(1);

        // O ciclo continua na rodada 2 (uma semana depois) e fecha o mercado dela no horário.
        andar("2024-04-20T21:29:00Z");
        assertThat(ciclo.avancar(false).status()).isEqualTo(StatusRodada.FECHADO);
        assertThat(contar("shedlock WHERE name = 'ciclo-rodada'")).isEqualTo(1);
    }

    @Test
    void patrimonioDepoisDaRodadaBateComPrecosMaisSaldo() {
        long usuario = jdbc.queryForObject("""
                INSERT INTO usuario (email, nome, papel, criado_em) VALUES ('ana@ciclo-rodada.test', 'Ana', 'USER', now())
                RETURNING id
                """, Long.class);
        long time = jdbc.queryForObject(
                "INSERT INTO time (usuario_id, nome, criado_em) VALUES (?, 'Time da Ana', now()) RETURNING id",
                Long.class, usuario);
        long escalacao = jdbc.queryForObject("""
                INSERT INTO escalacao (time_id, rodada_id, esquema_id, atualizada_em)
                VALUES (?, ?, (SELECT MIN(id) FROM esquema), now()) RETURNING id
                """, Long.class, time, rodadaId(1));
        // Todos os atletas com preço, C$ 5,00 cada um (poucos: a maioria só é criada pela ingestão).
        int escalados = jdbc.update("""
                INSERT INTO escalacao_atleta (escalacao_id, atleta_id, preco_compra)
                SELECT ?, ar.atleta_id, ar.preco FROM atleta_rodada ar WHERE ar.rodada_id = ?
                """, escalacao, rodadaId(1));
        BigDecimal custo = BigDecimal.valueOf(5L * escalados);
        BigDecimal saldo = new BigDecimal("100.00").subtract(custo);

        percorrer(1);

        BigDecimal precos = jdbc.queryForObject("""
                SELECT SUM(ar.preco) FROM escalacao_atleta ea
                JOIN atleta_rodada ar ON ar.atleta_id = ea.atleta_id AND ar.rodada_id = ?
                WHERE ea.escalacao_id = ?
                """, BigDecimal.class, rodadaId(2), escalacao);
        assertThat(precos).isNotEqualByComparingTo(custo);
        assertThat(jdbc.queryForObject("SELECT patrimonio FROM time_rodada WHERE time_id = ? AND rodada_id = ?",
                BigDecimal.class, time, rodadaId(1))).isEqualByComparingTo(precos.add(saldo));
        // A escalação repetida na rodada 2 custa os preços novos: o saldo não muda.
        assertThat(jdbc.queryForObject("""
                SELECT SUM(ea.preco_compra) FROM escalacao e JOIN escalacao_atleta ea ON ea.escalacao_id = e.id
                WHERE e.time_id = ? AND e.rodada_id = ?
                """, BigDecimal.class, time, rodadaId(2))).isEqualByComparingTo(precos);
    }

    @Test
    void retomaDepoisDeCairNoMeioSemDuplicarPontos() {
        fecharEIniciar(1);
        andar("2024-04-15T01:31:00Z");

        // Cai dentro da consolidação (depois de gravar os pontos, antes de mudar o status).
        times.falharConsolidar.set(true);
        assertThatThrownBy(() -> ciclo.avancar(true)).hasMessageContaining("queda simulada na consolidação");
        assertThat(statusDa(1)).isEqualTo("EM_APURACAO");
        assertThat(contar("atleta_rodada WHERE rodada_id = " + rodadaId(2))).isZero();
        int pontuados = contar("pontuacao_atleta_rodada");
        BigDecimal soma = somaPontos(1);
        int linhasRodada1 = contar("atleta_rodada WHERE rodada_id = " + rodadaId(1));

        // Retoma: consolida, mas cai na abertura da rodada 2 (depois de criar os preços).
        times.falharAbrir.set(true);
        assertThatThrownBy(() -> ciclo.avancar(true)).hasMessageContaining("queda simulada na abertura");
        assertThat(statusDa(1)).isEqualTo("CONSOLIDADA");
        assertThat(contar("ciclo_rodada WHERE aberta_em IS NOT NULL AND rodada_id = " + rodadaId(2))).isZero();
        int precosRodada2 = contar("atleta_rodada WHERE rodada_id = " + rodadaId(2));
        assertThat(precosRodada2).isGreaterThanOrEqualTo(linhasRodada1);

        // Retoma de novo: só termina a abertura. Nada duplicado, pontos iguais.
        ResumoCicloDto resumo = ciclo.avancar(true);
        assertThat(resumo.rodada()).isEqualTo(2);
        assertThat(contar("ciclo_rodada WHERE aberta_em IS NOT NULL AND rodada_id = " + rodadaId(2))).isEqualTo(1);
        assertThat(contar("pontuacao_atleta_rodada")).isEqualTo(pontuados);
        assertThat(somaPontos(1)).isEqualByComparingTo(soma);
        assertThat(contar("atleta_rodada WHERE rodada_id = " + rodadaId(1))).isEqualTo(linhasRodada1);
        assertThat(contar("atleta_rodada WHERE rodada_id = " + rodadaId(2))).isEqualTo(precosRodada2);
        assertThat(times.chamadas).containsExactly(
                "consolidar 1 sem-pontos=0", "consolidar 1 sem-pontos=0",
                "abrir 2 precos=" + precosRodada2, "abrir 2 precos=" + precosRodada2);

        // Rodar de novo não muda nada.
        ciclo.avancar(true);
        assertThat(contar("pontuacao_atleta_rodada")).isEqualTo(pontuados);
        assertThat(times.chamadas).hasSize(4);
    }

    @Test
    void jogoAdiadoRemarcadoOuAntecipadoNaoTravaAConsolidacaoEPontuaZero() {
        statusForcado.put(VITORIA_PALMEIRAS, "PST");
        // Remarcado para depois do 1º jogo da rodada 2 (fora da janela), ainda sem jogar.
        dataForcada.put(ATHLETICO_CUIABA, Instant.parse("2024-04-24T22:00:00Z"));
        // A apuração confere o status da rodada (1 requisição) e encontra o adiamento e a remarcação.
        // Mercado com fechamento gravado depois dos jogos de sábado: eles ficam "antecipados".
        jdbc.update("UPDATE rodada SET fechamento_mercado = '2024-04-13T23:59:00Z' WHERE id = ?", rodadaId(1));

        andar("2024-04-14T00:00:00Z");
        assertThat(ciclo.avancar(false).status()).isEqualTo(StatusRodada.EM_APURACAO);
        andar("2024-04-15T01:31:00Z");
        ResumoCicloDto resumo = ciclo.avancar(true);

        assertThat(statusDa(1)).isEqualTo("CONSOLIDADA");
        assertThat(resumo.rodada()).isEqualTo(2);
        // Partida antecipada com INVALIDA: os atletas pontuam 0 e não contam jogo.
        assertThat(pontos(1, FERNANDO)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM pontuacao_atleta_rodada p JOIN partida pa ON pa.id = p.partida_id
                JOIN mapeamento_externo m ON m.entidade = 'PARTIDA' AND m.id_interno = pa.id
                WHERE m.id_externo IN ('1180355', '1180364') AND (p.pontos <> 0 OR p.jogou OR NOT p.fora_da_janela)
                """, Integer.class)).isZero();
        assertThat(mercado(2, FERNANDO).get("jogos")).isEqualTo(0);
        // Uma partida dentro da janela pontua normalmente (Fluminense x Bragantino, domingo 00:00).
        assertThat(contar("pontuacao_atleta_rodada WHERE pontos <> 0")).isPositive();
    }

    @Test
    void comPartidaForaDaJanelaValidaOsPontosContam() {
        jdbc.update("UPDATE config_jogo SET partida_fora_janela = 'VALIDA' WHERE temporada_id = ?", temporada2024());
        jdbc.update("UPDATE rodada SET fechamento_mercado = '2024-04-13T23:59:00Z' WHERE id = ?", rodadaId(1));

        andar("2024-04-14T00:00:00Z");
        ciclo.avancar(false);
        andar("2024-04-15T01:31:00Z");
        ciclo.avancar(true);

        assertThat(statusDa(1)).isEqualTo("CONSOLIDADA");
        assertThat(pontos(1, FERNANDO)).isEqualByComparingTo(
                pontuacao.calculadora(2024).pontosAtleta(scoutsDe(INTER_BAHIA, FERNANDO)));
        assertThat(mercado(2, FERNANDO).get("jogos")).isEqualTo(1);
    }

    @Test
    void suspensaoPorCartoesApareceNaRodadaSeguinteEOManualPrevaleceAteLa() {
        jdbc.update("UPDATE config_jogo SET amarelos_para_suspensao = 2 WHERE temporada_id = ?", temporada2024());
        long interBahia = partida(INTER_BAHIA);
        fecharEIniciar(1);
        andar("2024-04-14T01:31:00Z");
        ciclo.avancar(true); // ingere Internacional x Bahia
        // Vermelho (lançado pelo ADMIN) para o Fernando, que também levou amarelo no jogo: suspenso por CV, e o
        // amarelo do jogo da expulsão não conta.
        ingestao.corrigirManual(interBahia, atleta(FERNANDO), Map.of("CV", 1), null, null);
        // Maurício também é expulso. O ADMIN tinha marcado dúvida (MANUAL) na rodada 1: vale até a abertura da 2.
        ingestao.corrigirManual(interBahia, atleta(MAURICIO), Map.of("CV", 1), null, null);
        statusAtletas.definirManual(atleta(MAURICIO), StatusAtleta.DUVIDA);
        ciclo.avancar(true);
        assertThat(statusDoAtleta(MAURICIO)).containsExactly("DUVIDA", "MANUAL");
        // Cai no meio da abertura da rodada 2; o ADMIN corrige o Bustos já para ela: a retomada não desfaz.
        times.falharAbrir.set(true);
        andar("2024-04-15T01:31:00Z");
        assertThatThrownBy(() -> ciclo.avancar(true)).hasMessageContaining("queda simulada na abertura");
        statusAtletas.definirManual(atleta(BUSTOS), StatusAtleta.DUVIDA);
        andar("2024-04-15T01:31:00Z");
        ciclo.avancar(true);
        assertThat(statusDa(1)).isEqualTo("CONSOLIDADA");

        assertThat(statusDoAtleta(FERNANDO)).containsExactly("SUSPENSO", "AUTOMATICO");
        assertThat(statusDoAtleta(MAURICIO)).containsExactly("SUSPENSO", "AUTOMATICO");
        assertThat(suspensao(FERNANDO, 2)).isEqualTo("CV");
        assertThat(suspensao(MAURICIO, 2)).isEqualTo("CV");
        // Bustos tem 1 amarelo de 2: ainda não suspenso.
        assertThat(statusDoAtleta(BUSTOS)).containsExactly("DUVIDA", "MANUAL");
        assertThat(suspensao(BUSTOS, 2)).isNull();

        // O ADMIN libera o Maurício na rodada 2; ao devolvê-lo ao automático, volta a suspenso (cumpre nela).
        statusAtletas.definirManual(atleta(MAURICIO), StatusAtleta.PROVAVEL);
        assertThat(statusDoAtleta(MAURICIO)).containsExactly("PROVAVEL", "MANUAL");
        statusAtletas.voltarAoAutomatico(atleta(MAURICIO));
        assertThat(statusDoAtleta(MAURICIO)).containsExactly("SUSPENSO", "AUTOMATICO");
        // Atualizar os contundidos no meio da rodada não tira a suspensão.
        statusAtletas.atualizarContundidos(2024, 2);
        assertThat(statusDoAtleta(MAURICIO)).containsExactly("SUSPENSO", "AUTOMATICO");

        // Rodada 2: Bustos leva o 2º amarelo.
        ingestao.corrigirManual(partida(INTER_BAHIA + DESLOCAMENTO_ID), atleta(BUSTOS), Map.of("CA", 1), true, 90);
        percorrer(2);

        // Fernando cumpriu a suspensão e volta a provável; Bustos fica suspenso para a rodada 3.
        assertThat(statusDoAtleta(FERNANDO)).containsExactly("PROVAVEL", "AUTOMATICO");
        assertThat(statusDoAtleta(BUSTOS)).containsExactly("SUSPENSO", "AUTOMATICO");
        assertThat(suspensao(BUSTOS, 3)).isEqualTo("AMARELOS");
        assertThat(statusDoAtleta(MAURICIO)).containsExactly("PROVAVEL", "AUTOMATICO");

        // Rodada 3: novo amarelo do Bustos. A contagem recomeçou depois da suspensão: 1 de 2, não suspende.
        ingestao.corrigirManual(partida(INTER_BAHIA + 2 * DESLOCAMENTO_ID), atleta(BUSTOS), Map.of("CA", 1), true, 90);
        percorrer(3);

        assertThat(suspensao(BUSTOS, 4)).isNull();
        assertThat(statusDoAtleta(BUSTOS)).containsExactly("PROVAVEL", "AUTOMATICO");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminInspecionaEForcaTransicoesValidadas() throws Exception {
        String admin = "/api/admin/rodadas";
        mvc.perform(get(admin + "/ciclo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(1))
                .andExpect(jsonPath("$.status").value("ABERTO"))
                .andExpect(jsonPath("$.mercadoAberto").value(true))
                .andExpect(jsonPath("$.fechamentoCalculado").value(true))
                .andExpect(jsonPath("$.transicoesPermitidas[0]").value("FECHADO"))
                .andExpect(jsonPath("$.detalhes.length()").value(10))
                .andExpect(jsonPath("$.pendencias.length()").value(10));
        mvc.perform(get("/api/rodadas/ciclo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABERTO"))
                .andExpect(jsonPath("$.detalhes").doesNotExist());

        // Transições inválidas: 409.
        transicao(1, "{\"status\": \"CONSOLIDADA\"}").andExpect(status().isConflict());
        transicao(2, "{\"status\": \"FECHADO\"}").andExpect(status().isConflict());
        transicao(1, "{}").andExpect(status().isBadRequest());

        // Fechar antes da hora: o fechamento passa a ser agora.
        transicao(1, "{\"status\": \"FECHADO\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FECHADO"));
        assertThat(jdbc.queryForObject("SELECT fechamento_mercado FROM rodada WHERE id = ?", OffsetDateTime.class,
                rodadaId(1)).toInstant()).isEqualTo(INICIO);
        // Reabrir exige fechamento no futuro.
        transicao(1, "{\"status\": \"ABERTO\", \"fechamentoMercado\": \"2024-04-10T11:00:00Z\"}")
                .andExpect(status().isConflict());
        transicao(1, "{\"status\": \"ABERTO\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABERTO"));
        mvc.perform(get(admin + "/1/ciclo")).andExpect(jsonPath("$.mercadoAberto").value(true))
                .andExpect(jsonPath("$.fechamentoMercado").value("2024-04-13T21:29:00Z"));

        // Força o ciclo inteiro: fecha, apura e consolida com pendências (jogos ainda não aconteceram).
        transicao(1, "{\"status\": \"FECHADO\"}").andExpect(status().isOk());
        mvc.perform(post(admin + "/1/apuracao").with(csrf())).andExpect(status().isConflict());
        transicao(1, "{\"status\": \"EM_APURACAO\"}").andExpect(status().isOk());
        mvc.perform(post(admin + "/1/apuracao").with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.pendencias.length()").value(10));
        transicao(1, "{\"status\": \"CONSOLIDADA\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSOLIDADA"));
        assertThat(contar("ciclo_rodada WHERE aberta_em IS NOT NULL AND rodada_id = " + rodadaId(2))).isEqualTo(1);
        transicao(1, "{\"status\": \"EM_APURACAO\"}").andExpect(status().isConflict());

        mvc.perform(post(admin + "/ciclo/avancar").with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("EXECUTADO"))
                .andExpect(jsonPath("$.rodada").value(2))
                .andExpect(jsonPath("$.status").value("ABERTO"));
    }

    @Test
    @WithMockUser
    void usuarioComumNaoForcaTransicoes() throws Exception {
        transicao(1, "{\"status\": \"FECHADO\"}").andExpect(status().isForbidden());
        mvc.perform(get("/api/rodadas/ciclo")).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------------------------------------------------

    private org.springframework.test.web.servlet.ResultActions transicao(int rodada, String corpo) throws Exception {
        return mvc.perform(post("/api/admin/rodadas/{n}/status", rodada).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    /** Fecha o mercado e inicia a apuração da rodada pelo relógio. */
    private void fecharEIniciar(int numero) {
        Instant primeiro = jdbc.queryForObject("SELECT MIN(data_hora) FROM partida WHERE rodada_id = ?",
                OffsetDateTime.class, rodadaId(numero)).toInstant();
        andar(primeiro.minus(Duration.ofMinutes(1)));
        assertThat(ciclo.avancar(false).status()).isEqualTo(StatusRodada.FECHADO);
        andar(primeiro);
        assertThat(ciclo.avancar(false).status()).isEqualTo(StatusRodada.EM_APURACAO);
    }

    /** Percorre a rodada inteira pelo relógio, até consolidar e abrir a seguinte. */
    private void percorrer(int numero) {
        fecharEIniciar(numero);
        Instant ultimo = jdbc.queryForObject("SELECT MAX(data_hora) FROM partida WHERE rodada_id = ?",
                OffsetDateTime.class, rodadaId(numero)).toInstant();
        andar(ultimo.plus(Duration.ofHours(4)).plus(Duration.ofMinutes(1)));
        ciclo.avancar(true);
        assertThat(statusDa(numero)).isEqualTo("CONSOLIDADA");
    }

    private void andar(String instante) {
        andar(Instant.parse(instante));
    }

    private void andar(Instant instante) {
        relogio.ajustar(instante);
        publicarTabela();
    }

    /** Tabela de 2024 como a API a mostraria no instante do relógio (toda a temporada e cada rodada). */
    private void publicarTabela() {
        JsonNode original;
        try {
            original = json.readTree(ApiFootballFalso.fixture("fixtures_71_2024.json"));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        Instant agora = relogio.instant();
        ArrayNode todas = json.createArrayNode();
        for (int rodada = 1; rodada <= RODADAS; rodada++) {
            for (JsonNode item : original.path("response")) {
                ObjectNode copia = item.deepCopy();
                ObjectNode fixture = (ObjectNode) copia.path("fixture");
                long id = fixture.path("id").asLong() + (rodada - 1) * DESLOCAMENTO_ID;
                Instant data = Instant.parse(fixture.path("date").asText().replace("+00:00", "Z"))
                        .plus(Duration.ofDays(7L * (rodada - 1)));
                data = dataForcada.getOrDefault(id, data);
                fixture.put("id", id);
                fixture.put("date", data.toString());
                ((ObjectNode) copia.path("league")).put("round", "Regular Season - " + rodada);
                boolean terminou = !agora.isBefore(data.plus(Duration.ofHours(2)));
                String curto = statusForcado.getOrDefault(id, terminou ? "FT" : "NS");
                ((ObjectNode) fixture.path("status")).put("short", curto);
                ObjectNode gols = (ObjectNode) copia.path("goals");
                if (!"FT".equals(curto)) {
                    gols.putNull("home");
                    gols.putNull("away");
                } else if (rodada > 1) {
                    gols.put("home", 0);
                    gols.put("away", 0);
                }
                todas.add(copia);
            }
        }
        ObjectNode corpo = ((ObjectNode) original.deepCopy());
        corpo.set("response", todas);
        corpo.put("results", todas.size());
        api.responder("fixtures", TABELA, corpo.toString());
        for (int rodada = 1; rodada <= RODADAS; rodada++) {
            api.responder("fixtures", rodadaNaApi(rodada), corpo.toString());
        }
    }

    private static Map<String, String> rodadaNaApi(int rodada) {
        return Map.of("league", "71", "season", "2024", "round", "Regular Season - " + rodada);
    }

    private com.fantasygoalfather.pontuacao.ScoutsAtleta scoutsDe(long fixture, String atletaExterno) {
        long atletaId = atleta(atletaExterno);
        Map<String, Integer> scouts = new HashMap<>();
        jdbc.query("SELECT codigo, quantidade FROM scout_atleta_partida WHERE partida_id = ? AND atleta_id = ?",
                rs -> {
                    scouts.put(rs.getString("codigo"), rs.getInt("quantidade"));
                }, partida(fixture), atletaId);
        Map<String, Object> part = jdbc.queryForMap("""
                SELECT pp.entrou_em_campo, pp.minutos, po.codigo FROM participacao_partida pp
                JOIN atleta a ON a.id = pp.atleta_id JOIN posicao po ON po.id = a.posicao_id
                WHERE pp.partida_id = ? AND pp.atleta_id = ?
                """, partida(fixture), atletaId);
        return new com.fantasygoalfather.pontuacao.ScoutsAtleta(atletaId, (String) part.get("codigo"), scouts,
                (Boolean) part.get("entrou_em_campo"), (Integer) part.get("minutos"));
    }

    private BigDecimal pontos(int rodada, String atletaExterno) {
        return jdbc.queryForObject("SELECT pontos FROM pontuacao_atleta_rodada WHERE rodada_id = ? AND atleta_id = ?",
                BigDecimal.class, rodadaId(rodada), atleta(atletaExterno));
    }

    private BigDecimal somaPontos(int rodada) {
        return jdbc.queryForObject("SELECT SUM(pontos) FROM atleta_rodada WHERE rodada_id = ?", BigDecimal.class,
                rodadaId(rodada));
    }

    private Map<String, Object> mercado(int rodada, String atletaExterno) {
        return jdbc.queryForMap("SELECT * FROM atleta_rodada WHERE rodada_id = ? AND atleta_id = ?", rodadaId(rodada),
                atleta(atletaExterno));
    }

    private List<String> statusDoAtleta(String atletaExterno) {
        Map<String, Object> a = jdbc.queryForMap("SELECT status, status_origem FROM atleta WHERE id = ?",
                atleta(atletaExterno));
        return List.of((String) a.get("status"), (String) a.get("status_origem"));
    }

    private String suspensao(String atletaExterno, int rodada) {
        return jdbc.queryForList("SELECT motivo FROM suspensao_atleta WHERE atleta_id = ? AND rodada_id = ?",
                String.class, atleta(atletaExterno), rodadaId(rodada)).stream().findFirst().orElse(null);
    }

    private String statusDa(int rodada) {
        return jdbc.queryForObject("SELECT status FROM rodada WHERE id = ?", String.class, rodadaId(rodada));
    }

    private long temporada2024() {
        return jdbc.queryForObject("SELECT id FROM temporada WHERE ano = 2024", Long.class);
    }

    private long rodadaId(int numero) {
        return jdbc.queryForObject("""
                SELECT r.id FROM rodada r JOIN temporada t ON t.id = r.temporada_id WHERE t.ano = 2024 AND r.numero = ?
                """, Long.class, numero);
    }

    private long partida(long fixture) {
        return interno("PARTIDA", String.valueOf(fixture));
    }

    private long atleta(String externo) {
        return interno("ATLETA", externo);
    }

    private long clube(String externo) {
        return interno("CLUBE", externo);
    }

    private long interno(String entidade, String externo) {
        return jdbc.queryForObject("""
                SELECT id_interno FROM mapeamento_externo
                WHERE entidade = ? AND provedor = 'API_FOOTBALL' AND id_externo = ?
                """, Long.class, entidade, externo);
    }

    private int contar(String tabelaECondicao) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM " + tabelaECondicao, Integer.class);
        return n == null ? 0 : n;
    }
}
