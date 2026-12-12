package com.fantasygoalfather.escalacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.fantasygoalfather.conta.SessaoUsuarioFilter;
import com.fantasygoalfather.conta.Usuario;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fantasygoalfather.mercado.AtletaRodada;
import com.fantasygoalfather.mercado.AtletaRodadaRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Times e escalação contra um Postgres real, com o relógio controlado: criar e editar o time, salvar a escalação
 * (cada regra violada devolve o seu código), a trava do mercado (423) e a visibilidade da escalação dos outros.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RelogioDeTeste.Config.class})
@ActiveProfiles("test")
class EscalacaoApiTests {

    private static final OffsetDateTime INICIO = OffsetDateTime.parse("2027-01-27T12:00:00Z");
    /** Fechamento do mercado da rodada 1 (gravado na rodada). */
    private static final OffsetDateTime FECHAMENTO = INICIO.plusHours(2);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RelogioDeTeste relogio;

    @Autowired
    private UsuarioRepository usuarios;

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
    private AtletaRodadaRepository precos;

    private Usuario ana;
    private Usuario beto;
    private Rodada rodada;
    private Clube clube;

    // Mercado da rodada 1. Time base no 4-3-3 (custo C$ 76): gol, lat1, lat2, zag1, zag2, mei1-3, ata1-3, tec.
    private Atleta gol;
    private Atleta lat1;
    private Atleta lat2;
    private Atleta zag1;
    private Atleta zag2;
    private Atleta zag3;
    private Atleta mei1;
    private Atleta mei2;
    private Atleta mei3;
    private Atleta ata1;
    private Atleta ata2;
    private Atleta ata3;
    private Atleta tec;
    private Atleta tec2;
    private Atleta craque;
    private Atleta machucado;
    private Atleta semClube;
    private Atleta semPreco;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE time_rodada, escalacao_atleta, escalacao, time, atleta_rodada, partida, atleta, rodada,"
                + " clube CASCADE");
        jdbc.update("DELETE FROM credito_patrimonio");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@escalacao.test'");
        jdbc.update("UPDATE config_jogo SET bloquear_indisponivel = FALSE");
        relogio.ajustar(INICIO);
    }

    @BeforeEach
    void mercado() {
        ana = usuarios.save(Usuario.doGoogle("ana@escalacao.test", "Ana", null, Papel.USER));
        beto = usuarios.save(Usuario.doGoogle("beto@escalacao.test", "Beto", null, Papel.USER));
        Temporada temporada = temporadas.findByAtualTrue().orElseThrow();
        rodada = rodadas.save(new Rodada(temporada, 1, StatusRodada.ABERTO, FECHAMENTO));
        clube = clubes.save(new Clube("Flamengo", "FLA", "fla.png"));
        gol = atleta("Goleiro", "GOL", "8.00");
        lat1 = atleta("Lateral 1", "LAT", "5.00");
        lat2 = atleta("Lateral 2", "LAT", "5.00");
        zag1 = atleta("Zagueiro 1", "ZAG", "5.00");
        zag2 = atleta("Zagueiro 2", "ZAG", "5.00");
        zag3 = atleta("Zagueiro 3", "ZAG", "5.00");
        mei1 = atleta("Meia 1", "MEI", "6.00");
        mei2 = atleta("Meia 2", "MEI", "6.00");
        mei3 = atleta("Meia 3", "MEI", "6.00");
        ata1 = atleta("Atacante 1", "ATA", "7.00");
        ata2 = atleta("Atacante 2", "ATA", "7.00");
        ata3 = atleta("Atacante 3", "ATA", "7.00");
        tec = atleta("Técnico", "TEC", "9.00");
        tec2 = atleta("Técnico 2", "TEC", "9.00");
        craque = atleta("Craque", "ATA", "40.00");
        machucado = atletas.save(new Atleta("Machucado", "Machucado", posicoes.findByCodigo("ATA").orElseThrow(),
                clube, StatusAtleta.CONTUNDIDO));
        precos.save(new AtletaRodada(machucado, rodada, new BigDecimal("4.00"), BigDecimal.ZERO, BigDecimal.ZERO, 0));
        semClube = atletas.save(new Atleta("Sem Clube", "Sem Clube", posicoes.findByCodigo("ATA").orElseThrow(), null,
                StatusAtleta.PROVAVEL));
        precos.save(new AtletaRodada(semClube, rodada, new BigDecimal("3.00"), BigDecimal.ZERO, BigDecimal.ZERO, 0));
        semPreco = atletas.save(new Atleta("Sem Preço", "Sem Preço", posicoes.findByCodigo("ATA").orElseThrow(),
                clube, StatusAtleta.PROVAVEL));
    }

    // ---------------------------------------------------------------- time

    @Test
    void anonimoRecebe401() throws Exception {
        mvc.perform(get("/api/times/meu")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/times/meu/escalacao")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/times/meu/escalacao").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo("4-3-3", ata1, timeBase()))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/times/1/rodadas/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void criaEEditaOTimeComPatrimonioInicial() throws Exception {
        mvc.perform(get("/api/times/meu").with(como(ana)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TIME_INEXISTENTE"));

        mvc.perform(salvarTime(ana, "{\"nome\": \"  Galáticos \", \"escudo\": \"escudo-3\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Galáticos"))
                .andExpect(jsonPath("$.escudo").value("escudo-3"))
                .andExpect(jsonPath("$.temporada").value(2027))
                .andExpect(jsonPath("$.patrimonio").value(100.0));

        mvc.perform(salvarTime(ana, "{\"nome\": \"Galáticos FC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Galáticos FC"))
                .andExpect(jsonPath("$.escudo").value(nullValue()));
        mvc.perform(get("/api/times/meu").with(como(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Galáticos FC"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM time", Integer.class)).isEqualTo(1);

        // Nome único sem diferenciar maiúsculas; nome curto é 400.
        mvc.perform(salvarTime(beto, "{\"nome\": \"galáticos fc\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("NOME_EM_USO"));
        mvc.perform(salvarTime(beto, "{\"nome\": \"ab\"}")).andExpect(status().isBadRequest());

        Long id = idDoTime(ana);
        mvc.perform(get("/api/times/" + id).with(como(beto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Galáticos FC"))
                .andExpect(jsonPath("$.patrimonio").value(100.0));
    }

    // ---------------------------------------------------------------- escalação

    @Test
    void salvaAEscalacaoComOPrecoDoMercado() throws Exception {
        criarTime(ana, "Time da Ana");
        mvc.perform(get("/api/times/meu/escalacao").with(como(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(1))
                .andExpect(jsonPath("$.mercadoAberto").value(true))
                .andExpect(jsonPath("$.esquema").value(nullValue()))
                .andExpect(jsonPath("$.atletas", hasSize(0)))
                .andExpect(jsonPath("$.saldo").value(100.0));

        // Atleta contundido é aceito (bloquear_indisponivel = FALSE), com aviso.
        Atleta[] time = timeBase();
        time[10] = machucado;
        salvarEscalacao(ana, corpo("4-3-3", mei1, time))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esquema").value("4-3-3"))
                .andExpect(jsonPath("$.capitaoId").value(mei1.getId()))
                .andExpect(jsonPath("$.copiada").value(false))
                .andExpect(jsonPath("$.patrimonio").value(100.0))
                .andExpect(jsonPath("$.custo").value(73.0))
                .andExpect(jsonPath("$.saldo").value(27.0))
                .andExpect(jsonPath("$.atletas", hasSize(12)))
                .andExpect(jsonPath("$.atletas[*].posicao",
                        contains("GOL", "LAT", "LAT", "ZAG", "ZAG", "MEI", "MEI", "MEI", "ATA", "ATA", "ATA", "TEC")))
                .andExpect(jsonPath("$.atletas[?(@.capitao == true)].id").value(contains(mei1.getId().intValue())))
                .andExpect(jsonPath("$.atletas[0].clube.abreviacao").value("FLA"))
                .andExpect(jsonPath("$.avisos", hasSize(1)))
                .andExpect(jsonPath("$.avisos[0].codigo").value("ATLETA_INDISPONIVEL"))
                .andExpect(jsonPath("$.avisos[0].atletaId").value(machucado.getId()));

        // Salvar de novo troca a escalação inteira; o preço de compra é o do mercado.
        salvarEscalacao(ana, corpo("4-3-3", ata1, timeBase())).andExpect(status().isOk())
                .andExpect(jsonPath("$.custo").value(76.0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM escalacao", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT ea.preco_compra FROM escalacao_atleta ea WHERE ea.atleta_id = ?
                """, BigDecimal.class, gol.getId())).isEqualByComparingTo("8.00");

        mvc.perform(get("/api/times/meu/escalacao").with(como(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capitaoId").value(ata1.getId()))
                .andExpect(jsonPath("$.atletas", hasSize(12)))
                .andExpect(jsonPath("$.avisos", hasSize(0)));
    }

    @Test
    void creditoDePatrimonioAumentaOLimiteDaEscalacao() throws Exception {
        criarTime(ana, "Time da Ana");
        // Base (C$ 76) com o Craque (C$ 40) no lugar do Atacante 3 (C$ 7): C$ 109, acima dos C$ 100 iniciais.
        String caro = corpo("4-3-3", ata1, trocar(timeBase(), 10, craque));
        assertErro(caro, "PATRIMONIO_INSUFICIENTE", null, null);

        jdbc.update("""
                INSERT INTO credito_patrimonio (temporada_id, rodada_numero, valor, motivo, criado_em)
                VALUES (?, 1, 10, 'Patrocínio', now())
                """, rodada.getTemporada().getId());
        salvarEscalacao(ana, caro)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patrimonio").value(110.0))
                .andExpect(jsonPath("$.custo").value(109.0))
                .andExpect(jsonPath("$.saldo").value(1.0))
                .andExpect(jsonPath("$.creditos[0].motivo").value("Patrocínio"))
                .andExpect(jsonPath("$.creditos[0].valor").value(10.0));
    }

    @Test
    void precoDaUltimaRodadaComPrecosQuandoARodadaAindaNaoTem() throws Exception {
        // Rodada 1 consolidada, rodada 2 aberta sem preços (valorização pendente): vale o preço da rodada 1.
        jdbc.update("UPDATE rodada SET status = 'CONSOLIDADA' WHERE id = ?", rodada.getId());
        rodadas.save(new Rodada(rodada.getTemporada(), 2, StatusRodada.ABERTO, FECHAMENTO));
        criarTime(ana, "Time da Ana");

        salvarEscalacao(ana, corpo("4-3-3", ata1, timeBase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(2))
                .andExpect(jsonPath("$.custo").value(76.0));
    }

    @Test
    void cadaRegraVioladaDevolveOSeuCodigo() throws Exception {
        criarTime(ana, "Time da Ana");
        Atleta[] base = timeBase();

        assertErro(corpo("9-9-9", ata1, base), "ESQUEMA_INVALIDO", null, null);
        assertErro(corpo("4-4-2", ata1, base), "ESQUEMA_POSICAO", "MEI", null);
        assertErro(corpo("4-3-3", ata1, trocar(base, 2, zag3)), "ESQUEMA_POSICAO", "LAT", null);
        assertErro(corpo("4-3-3", ata1, mais(base, tec2)), "TECNICO_UNICO", "TEC", tec2.getId());
        assertErro(corpo("4-3-3", ata1, trocar(base, 4, zag1)), "ATLETA_REPETIDO", "ZAG", zag1.getId());
        List<Long> comInexistente = new ArrayList<>(ids(base));
        comInexistente.set(10, 987654L);
        assertErro(corpo("4-3-3", ata1.getId(), comInexistente), "ATLETA_INEXISTENTE", null, 987654L);
        assertErro(corpo("4-3-3", ata1, trocar(base, 10, semClube)), "ATLETA_SEM_CLUBE", "ATA", semClube.getId());
        assertErro(corpo("4-3-3", ata1, trocar(base, 10, semPreco)), "ATLETA_SEM_PRECO", "ATA", semPreco.getId());
        assertErro(corpo("4-3-3", ata1, trocar(trocar(base, 9, craque), 10, craqueDois())), "PATRIMONIO_INSUFICIENTE",
                null, null);
        assertErro(corpo("4-3-3", null, base), "CAPITAO_AUSENTE", null, null);
        assertErro(corpo("4-3-3", craque, base), "CAPITAO_FORA_DO_TIME", "ATA", craque.getId());
        assertErro(corpo("4-3-3", tec, base), "CAPITAO_TECNICO", "TEC", tec.getId());

        jdbc.update("UPDATE config_jogo SET bloquear_indisponivel = TRUE");
        assertErro(corpo("4-3-3", ata1, trocar(base, 10, machucado)), "ATLETA_INDISPONIVEL", "ATA",
                machucado.getId());

        // Vários erros de uma vez, todos na lista.
        salvarEscalacao(ana, corpo("4-3-3", tec, trocar(base, 4, zag1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erros[*].codigo",
                        contains("ATLETA_REPETIDO", "ESQUEMA_POSICAO", "CAPITAO_TECNICO")))
                .andExpect(jsonPath("$.detail").value("A escalação tem 3 problemas"));

        // Corpo sem atletas: 400 da validação do request.
        salvarEscalacao(ana, "{\"esquema\": \"4-3-3\"}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM escalacao", Integer.class)).isZero();
    }

    @Test
    void semTimeNaoEscala() throws Exception {
        salvarEscalacao(ana, corpo("4-3-3", ata1, timeBase()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TIME_INEXISTENTE"));
    }

    @Test
    void mercadoFechadoRecusaQualquerAlteracaoCom423() throws Exception {
        criarTime(ana, "Time da Ana");
        salvarEscalacao(ana, corpo("4-3-3", ata1, timeBase())).andExpect(status().isOk());

        // No horário do fechamento o mercado já está fechado.
        relogio.ajustar(FECHAMENTO);
        salvarEscalacao(ana, corpo("4-3-3", ata2, timeBase()))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.codigo").value("MERCADO_FECHADO"))
                .andExpect(jsonPath("$.erros[0].codigo").value("MERCADO_FECHADO"));
        mvc.perform(get("/api/times/meu/escalacao").with(como(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mercadoAberto").value(false))
                .andExpect(jsonPath("$.capitaoId").value(ata1.getId()));

        // Antes do horário, mas com a rodada já fora do status ABERTO (fechamento manual): também 423.
        relogio.ajustar(INICIO);
        jdbc.update("UPDATE rodada SET status = 'FECHADO' WHERE id = ?", rodada.getId());
        salvarEscalacao(ana, corpo("4-3-3", ata2, timeBase())).andExpect(status().isLocked());
        assertThat(jdbc.queryForObject("SELECT capitao_id FROM escalacao", Long.class)).isEqualTo(ata1.getId());
    }

    @Test
    void escalacaoDosOutrosSoApareceDepoisDoFechamento() throws Exception {
        criarTime(ana, "Time da Ana");
        criarTime(beto, "Time do Beto");
        salvarEscalacao(ana, corpo("4-3-3", ata1, timeBase())).andExpect(status().isOk());
        Long timeDaAna = idDoTime(ana);

        mvc.perform(get("/api/times/" + timeDaAna + "/rodadas/1").with(como(beto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ESCALACAO_OCULTA"));
        mvc.perform(get("/api/times/" + timeDaAna + "/rodadas/1").with(como(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atletas", hasSize(12)));

        relogio.ajustar(FECHAMENTO.plusMinutes(1));
        mvc.perform(get("/api/times/" + timeDaAna + "/rodadas/1").with(como(beto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.time.nome").value("Time da Ana"))
                .andExpect(jsonPath("$.esquema").value("4-3-3"))
                .andExpect(jsonPath("$.pontos").value(nullValue()))
                .andExpect(jsonPath("$.atletas", hasSize(12)));

        mvc.perform(get("/api/times/" + timeDaAna + "/rodadas/9").with(como(beto))).andExpect(status().isNotFound());
        mvc.perform(get("/api/times/999999/rodadas/1").with(como(beto))).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- apoio

    // ---------------------------------------------------------------- reservas (#55)

    @Test
    void salvaAsReservasForaDoCustoECopiaComAEscalacao() throws Exception {
        criarTime(ana, "Time da Ana");
        Atleta golReserva = atleta("Goleiro reserva", "GOL", "4.00");
        String comReservas = corpo("4-3-3", ata1, timeBase()).replace("}",
                ", \"reservas\": [" + zag3.getId() + ", " + golReserva.getId() + ", " + machucado.getId() + "]}");

        salvarEscalacao(ana, comReservas)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custo").value(76.0))
                .andExpect(jsonPath("$.reservas", hasSize(3)))
                .andExpect(jsonPath("$.reservas[*].posicao", contains("GOL", "ZAG", "ATA")))
                .andExpect(jsonPath("$.reservas[0].preco").value(4.0))
                .andExpect(jsonPath("$.reservas[0].substituiu").value(nullValue()))
                .andExpect(jsonPath("$.avisos[0].atletaId").value(machucado.getId()));

        // Sem o campo, a escalação fica sem reservas.
        salvarEscalacao(ana, corpo("4-3-3", ata1, timeBase())).andExpect(status().isOk())
                .andExpect(jsonPath("$.reservas", hasSize(0)));
    }

    @Test
    void reservaCaroOuDePosicaoRepetidaEh422() throws Exception {
        criarTime(ana, "Time da Ana");

        assertErro(corpo("4-3-3", ata1, timeBase()).replace("}", ", \"reservas\": [" + craque.getId() + "]}"),
                "RESERVA_CARO", "ATA", craque.getId());
        assertErro(corpo("4-3-3", ata1, timeBase()).replace("}", ", \"reservas\": [" + tec2.getId() + "]}"),
                "RESERVA_TECNICO", "TEC", tec2.getId());
        Atleta outroZag = atleta("Zagueiro 4", "ZAG", "5.00");
        assertErro(corpo("4-3-3", ata1, timeBase()).replace("}",
                ", \"reservas\": [" + zag3.getId() + ", " + outroZag.getId() + "]}"),
                "RESERVA_POSICAO_REPETIDA", "ZAG", outroZag.getId());

        jdbc.update("UPDATE config_jogo SET reservas = FALSE");
        try {
            assertErro(corpo("4-3-3", ata1, timeBase()).replace("}", ", \"reservas\": [" + zag3.getId() + "]}"),
                    "RESERVAS_DESATIVADAS", null, null);
        } finally {
            jdbc.update("UPDATE config_jogo SET reservas = TRUE");
        }
    }

    // ---------------------------------------------------------------- reserva de luxo (#33)

    @Test
    void salvaOReservaDeLuxoEntreOsReservas() throws Exception {
        criarTime(ana, "Time da Ana");
        Atleta golReserva = atleta("Goleiro reserva", "GOL", "4.00");
        String comLuxo = corpo("4-3-3", ata1, timeBase()).replace("}", ", \"reservas\": [" + zag3.getId() + ", "
                + golReserva.getId() + "], \"reservaLuxo\": " + zag3.getId() + "}");

        salvarEscalacao(ana, comLuxo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservas[*].posicao", contains("GOL", "ZAG")))
                .andExpect(jsonPath("$.reservas[*].luxo", contains(false, true)));
    }

    @Test
    void reservaDeLuxoForaDoBancoOuDesligadaEh422() throws Exception {
        criarTime(ana, "Time da Ana");

        assertErro(corpo("4-3-3", ata1, timeBase()).replace("}",
                ", \"reservas\": [" + zag3.getId() + "], \"reservaLuxo\": " + ata1.getId() + "}"),
                "RESERVA_LUXO_FORA_DO_BANCO", "ATA", ata1.getId());

        jdbc.update("UPDATE config_jogo SET reserva_luxo = FALSE");
        try {
            assertErro(corpo("4-3-3", ata1, timeBase()).replace("}",
                    ", \"reservas\": [" + zag3.getId() + "], \"reservaLuxo\": " + zag3.getId() + "}"),
                    "RESERVA_LUXO_DESATIVADA", "ZAG", zag3.getId());
        } finally {
            jdbc.update("UPDATE config_jogo SET reserva_luxo = TRUE");
        }
    }

    private Atleta atleta(String apelido, String posicao, String preco) {
        Atleta atleta = atletas.save(new Atleta(apelido, apelido, posicoes.findByCodigo(posicao).orElseThrow(), clube,
                StatusAtleta.PROVAVEL));
        precos.save(new AtletaRodada(atleta, rodada, new BigDecimal(preco), BigDecimal.ZERO, BigDecimal.ZERO, 0));
        return atleta;
    }

    private Atleta craqueDois() {
        return atleta("Craque 2", "ATA", "40.00");
    }

    private Atleta[] timeBase() {
        return new Atleta[] {gol, lat1, lat2, zag1, zag2, mei1, mei2, mei3, ata1, ata2, ata3, tec};
    }

    private static Atleta[] trocar(Atleta[] time, int indice, Atleta atleta) {
        Atleta[] copia = time.clone();
        copia[indice] = atleta;
        return copia;
    }

    private static Atleta[] mais(Atleta[] time, Atleta atleta) {
        Atleta[] copia = Arrays.copyOf(time, time.length + 1);
        copia[time.length] = atleta;
        return copia;
    }

    private static List<Long> ids(Atleta... time) {
        return Arrays.stream(time).map(Atleta::getId).toList();
    }

    private static String corpo(String esquema, Atleta capitao, Atleta... time) {
        return corpo(esquema, capitao == null ? null : capitao.getId(), ids(time));
    }

    private static String corpo(String esquema, Long capitao, List<Long> ids) {
        return "{\"esquema\": \"" + esquema + "\", \"capitao\": " + capitao + ", \"atletas\": ["
                + ids.stream().map(String::valueOf).collect(Collectors.joining(", ")) + "]}";
    }

    private void assertErro(String corpo, String codigo, String vaga, Long atletaId) throws Exception {
        ResultActions resposta = salvarEscalacao(ana, corpo)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Escalação inválida"))
                .andExpect(jsonPath("$.codigo").value("ESCALACAO_INVALIDA"))
                .andExpect(jsonPath("$.erros[0].codigo").value(codigo))
                .andExpect(jsonPath("$.erros[0].mensagem").isNotEmpty());
        resposta.andExpect(vaga == null ? jsonPath("$.erros[0].vaga").value(nullValue())
                : jsonPath("$.erros[0].vaga").value(vaga));
        resposta.andExpect(atletaId == null ? jsonPath("$.erros[0].atletaId").value(nullValue())
                : jsonPath("$.erros[0].atletaId").value(atletaId));
    }

    private ResultActions salvarEscalacao(Usuario usuario, String corpo) throws Exception {
        return mvc.perform(put("/api/times/meu/escalacao").with(como(usuario)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private RequestBuilder salvarTime(Usuario usuario, String corpo) {
        return put("/api/times/meu").with(como(usuario)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo);
    }

    private void criarTime(Usuario usuario, String nome) throws Exception {
        mvc.perform(salvarTime(usuario, "{\"nome\": \"" + nome + "\"}")).andExpect(status().isCreated());
    }

    private Long idDoTime(Usuario usuario) {
        return jdbc.queryForObject("SELECT id FROM time WHERE usuario_id = ?", Long.class, usuario.getId());
    }

    private static RequestPostProcessor como(Usuario usuario) {
        return authentication(SessaoUsuarioFilter.autenticar(usuario));
    }
}
