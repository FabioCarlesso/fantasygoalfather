package com.fantasygoalfather.liga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.SessaoUsuarioFilter;
import com.fantasygoalfather.conta.Usuario;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fantasygoalfather.escalacao.RelogioDeTeste;
import com.fantasygoalfather.escalacao.Time;
import com.fantasygoalfather.escalacao.TimeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Ligas contra um Postgres real: gestão, convite, ranking, destaques e o sigilo com o mercado aberto. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RelogioDeTeste.Config.class})
@ActiveProfiles("test")
class LigaApiTests {

    private static final OffsetDateTime AGORA = OffsetDateTime.parse("2027-01-27T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private RelogioDeTeste relogio;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private TemporadaRepository temporadas;

    @Autowired
    private RodadaRepository rodadas;

    @Autowired
    private TimeRepository times;

    private Usuario chefe;
    private Usuario ana;
    private Usuario beto;
    private Usuario semTime;
    private Usuario deFora;
    private Time timeDaAna;
    private Time timeDoBeto;
    private Rodada r1;
    private Rodada r2;
    private Rodada r3;
    private long liga;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE liga, liga_membro, time_rodada, escalacao_atleta, escalacao, time, atleta_rodada,"
                + " pontuacao_atleta_rodada, partida, atleta, rodada, clube CASCADE");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@liga.test'");
        relogio.ajustar(AGORA);
    }

    @BeforeEach
    void cenario() throws Exception {
        chefe = usuario("Chefe", Papel.ADMIN);
        ana = usuario("Ana", Papel.USER);
        beto = usuario("Beto", Papel.USER);
        semTime = usuario("Sem Time", Papel.USER);
        deFora = usuario("De Fora", Papel.USER);
        timeDaAna = time(ana, "Time da Ana");
        timeDoBeto = time(beto, "Time do Beto");
        time(deFora, "Time de Fora");
        Temporada temporada = temporadas.findByAtualTrue().orElseThrow();
        r1 = rodadas.save(new Rodada(temporada, 1, StatusRodada.CONSOLIDADA, AGORA.minusDays(14)));
        r2 = rodadas.save(new Rodada(temporada, 2, StatusRodada.CONSOLIDADA, AGORA.minusDays(7)));
        r3 = rodadas.save(new Rodada(temporada, 3, StatusRodada.ABERTO, AGORA.plusHours(2)));

        String corpo = chamar(chefe, post("/api/admin/ligas"), "{\"nome\": \" Garela \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Garela"))
                .andExpect(jsonPath("$.tipo").value("PONTOS_CORRIDOS"))
                .andExpect(jsonPath("$.desempate", contains("MAIOR_PONTUACAO", "PATRIMONIO")))
                .andExpect(jsonPath("$.membros").value(1))
                .andExpect(jsonPath("$.conviteAtivo").value(false))
                .andReturn().getResponse().getContentAsString();
        liga = json.readTree(corpo).path("id").asLong();
        for (Usuario u : new Usuario[] {ana, beto, semTime}) {
            adicionar(u);
        }
    }

    // ---------------------------------------------------------------- gestão e convite

    @Test
    void soOAdminGerenciaESoMembroOuAdminVe() throws Exception {
        mvc.perform(get("/api/ligas")).andExpect(status().isUnauthorized());
        ver(ana, "/api/admin/ligas").andExpect(status().isForbidden());
        chamar(ana, post("/api/admin/ligas"), "{\"nome\": \"Minha\"}").andExpect(status().isForbidden());
        chamar(ana, post("/api/admin/ligas/" + liga + "/convite"), null).andExpect(status().isForbidden());

        ver(deFora, "/api/ligas").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        ver(deFora, "/api/ligas/" + liga + "/ranking").andExpect(status().isNotFound());
        ver(deFora, "/api/ligas/" + liga + "/destaques").andExpect(status().isNotFound());
        ver(ana, "/api/ligas").andExpect(jsonPath("$[0].id").value(liga)).andExpect(jsonPath("$[0].membros").value(4));

        // O ADMIN vê mesmo fora da liga.
        mvc.perform(delete("/api/admin/ligas/" + liga + "/membros/" + chefe.getId()).with(csrf()).with(como(chefe)))
                .andExpect(status().isNoContent());
        ver(chefe, "/api/ligas").andExpect(jsonPath("$", hasSize(0)));
        ver(chefe, "/api/ligas/" + liga + "/ranking").andExpect(status().isOk())
                .andExpect(jsonPath("$.linhas", hasSize(3)));
        ver(chefe, "/api/admin/ligas/" + liga + "/membros")
                .andExpect(jsonPath("$[*].nome", contains("Ana", "Beto", "Sem Time")))
                .andExpect(jsonPath("$[2].timeId").value(nullValue()));

        chamar(chefe, post("/api/admin/ligas"), "{\"nome\": \"  \"}").andExpect(status().isBadRequest());
        chamar(chefe, post("/api/admin/ligas/" + liga + "/membros"), "{\"usuarioId\": 0}")
                .andExpect(status().isNotFound());
        chamar(chefe, put("/api/admin/ligas/" + liga), "{\"nome\": \"Nova\", \"desempate\": [\"PATRIMONIO\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desempate", contains("PATRIMONIO")));
        // Sem desempate no corpo: mantém o configurado.
        chamar(chefe, put("/api/admin/ligas/" + liga), "{\"nome\": \"Novíssima\"}").andExpect(status().isOk());
        ver(ana, "/api/ligas").andExpect(jsonPath("$[0].nome").value("Novíssima"))
                .andExpect(jsonPath("$[0].desempate", contains("PATRIMONIO")));
    }

    @Test
    void conviteEhCompartilhadoERevogavel() throws Exception {
        String token = gerarConvite();
        assertThat(jdbc.queryForObject("SELECT convite_hash FROM liga WHERE id = ?", String.class, liga))
                .hasSize(64).isNotEqualTo(token);

        // Só logado.
        mvc.perform(get("/api/ligas/convites/" + token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ligas/convites/" + token + "/entrar").with(csrf())).andExpect(status().isUnauthorized());

        ver(deFora, "/api/ligas/convites/" + token).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Garela"))
                .andExpect(jsonPath("$.jaSouMembro").value(false));
        entrar(deFora, token).andExpect(status().isOk()).andExpect(jsonPath("$.membros").value(5));
        // Idempotente, e o mesmo link serve para outra pessoa.
        entrar(deFora, token).andExpect(status().isOk()).andExpect(jsonPath("$.membros").value(5));
        Usuario outro = usuario("Outro", Papel.USER);
        entrar(outro, token).andExpect(status().isOk()).andExpect(jsonPath("$.membros").value(6));
        ver(deFora, "/api/ligas/convites/" + token).andExpect(jsonPath("$.jaSouMembro").value(true));

        // Um novo link troca o anterior; revogado, nenhum vale.
        String novo = gerarConvite();
        entrar(semTime, token).andExpect(status().isNotFound());
        ver(semTime, "/api/ligas/convites/" + novo).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/ligas/" + liga + "/convite").with(csrf()).with(como(chefe)))
                .andExpect(status().isNoContent());
        ver(semTime, "/api/ligas/convites/" + novo).andExpect(status().isNotFound());
        entrar(semTime, novo).andExpect(status().isNotFound());
        ver(semTime, "/api/ligas/convites/qualquer").andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- ranking

    @Test
    void rankingRefleteAConsolidacaoEQuemNaoEscalouTemZero() throws Exception {
        resultado(timeDaAna, r1, "60.00", "101.00");
        resultado(timeDoBeto, r1, "50.00", "100.00");
        resultado(timeDaAna, r2, "10.00", "99.00");
        resultado(timeDoBeto, r2, "45.50", "104.00");
        escalar(timeDaAna, r2);
        escalar(timeDoBeto, r2);
        // Rodada não consolidada não conta.
        resultado(timeDaAna, r3, "500.00", "500.00");

        ver(ana, ranking("")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(2))
                .andExpect(jsonPath("$.rodadas", contains(1, 2)))
                .andExpect(jsonPath("$.linhas[*].participante", contains("Beto", "Ana", "Chefe", "Sem Time")))
                .andExpect(jsonPath("$.linhas[*].posicaoGeral", contains(1, 2, 3, 4)))
                .andExpect(jsonPath("$.linhas[0].pontosGeral").value(95.5))
                .andExpect(jsonPath("$.linhas[0].variacaoGeral").value(1))
                .andExpect(jsonPath("$.linhas[0].pontosRodada").value(45.5))
                .andExpect(jsonPath("$.linhas[0].patrimonio").value(104.0))
                .andExpect(jsonPath("$.linhas[1].eu").value(true))
                .andExpect(jsonPath("$.linhas[1].variacaoGeral").value(-1))
                .andExpect(jsonPath("$.linhas[1].escalou").value(true))
                .andExpect(jsonPath("$.linhas[3].timeId").value(nullValue()))
                .andExpect(jsonPath("$.linhas[3].escalou").value(false))
                .andExpect(jsonPath("$.linhas[3].pontosGeral").value(0));
        ver(ana, ranking("?rodada=1")).andExpect(jsonPath("$.linhas[0].participante").value("Ana"))
                .andExpect(jsonPath("$.linhas[0].variacaoGeral").value(nullValue()));
        ver(ana, ranking("?rodada=3")).andExpect(status().isNotFound());

        // Correção reprocessada pelo ADMIN: nada fica em cache.
        resultado(timeDaAna, r1, "90.00", "101.00");
        ver(ana, ranking("")).andExpect(jsonPath("$.linhas[0].participante").value("Ana"))
                .andExpect(jsonPath("$.linhas[0].pontosGeral").value(100.0));
    }

    @Test
    void semRodadaConsolidadaTodosTemZero() throws Exception {
        jdbc.update("UPDATE rodada SET status = 'ABERTO'");
        ver(ana, ranking("")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(nullValue()))
                .andExpect(jsonPath("$.rodadas", hasSize(0)))
                .andExpect(jsonPath("$.linhas", hasSize(4)))
                .andExpect(jsonPath("$.linhas[0].patrimonio").value(100.0));
        ver(ana, destaques("")).andExpect(status().isOk()).andExpect(jsonPath("$.rodada").value(nullValue()))
                .andExpect(jsonPath("$.mito").value(nullValue()));
    }

    @Test
    void desempateSegueAConfiguracaoDaLiga() throws Exception {
        resultado(timeDaAna, r1, "70.00", "100.00");
        resultado(timeDaAna, r2, "30.00", "90.00");
        resultado(timeDoBeto, r1, "50.00", "100.00");
        resultado(timeDoBeto, r2, "50.00", "120.00");
        ver(ana, ranking("")).andExpect(jsonPath("$.linhas[0].participante").value("Ana"));
        chamar(chefe, put("/api/admin/ligas/" + liga), "{\"nome\": \"Garela\", \"desempate\": [\"PATRIMONIO\"]}")
                .andExpect(status().isOk());
        ver(ana, ranking("")).andExpect(jsonPath("$.linhas[0].participante").value("Beto"));
    }

    // ---------------------------------------------------------------- turnos e meses (#28)

    @Test
    void rankingDoMesSoContaAsRodadasDoPeriodoEOVencedorFicaNoHistorico() throws Exception {
        // Rodada 1 em abril; a 2 começa em 30/04 (termina em maio), então é de abril; a 3 é de maio.
        jogo(r1, "2026-04-25T19:00:00-03:00");
        jogo(r2, "2026-04-30T21:30:00-03:00");
        jogo(r2, "2026-05-02T16:00:00-03:00");
        jogo(r3, "2026-05-09T16:00:00-03:00");
        resultado(timeDaAna, r1, "80.00", "120.00");
        resultado(timeDoBeto, r1, "10.00", "90.00");
        resultado(timeDaAna, r2, "10.00", "110.00");
        resultado(timeDoBeto, r2, "30.00", "95.00");

        // Sem a premiação mensal, só os turnos.
        ver(ana, periodos()).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", contains("TURNO-1", "TURNO-2")));
        ver(ana, ranking("?periodo=MES-2026-04")).andExpect(status().isNotFound());
        chamar(chefe, put("/api/admin/ligas/" + liga), "{\"nome\": \"Garela\", \"premiacaoMensal\": true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.premiacaoMensal").value(true))
                .andExpect(jsonPath("$.desempate", contains("MAIOR_PONTUACAO", "PATRIMONIO")));

        ver(ana, periodos()).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", contains("TURNO-1", "TURNO-2", "MES-2026-04", "MES-2026-05")))
                .andExpect(jsonPath("$[0].status").value("EM_ANDAMENTO"))
                .andExpect(jsonPath("$[0].encerradas").value(2))
                .andExpect(jsonPath("$[1].status").value("FUTURO"))
                .andExpect(jsonPath("$[1].podio", hasSize(0)))
                // Abril (rodadas 1 e 2) acabou: Ana 90 x Beto 40.
                .andExpect(jsonPath("$[2].nome").value("Abril"))
                .andExpect(jsonPath("$[2].rodadas", contains(1, 2)))
                .andExpect(jsonPath("$[2].status").value("ENCERRADO"))
                .andExpect(jsonPath("$[2].podio", hasSize(3)))
                .andExpect(jsonPath("$[2].podio[0].participante").value("Ana"))
                .andExpect(jsonPath("$[2].podio[0].pontos").value(90.0))
                .andExpect(jsonPath("$[2].podio[0].eu").value(true))
                .andExpect(jsonPath("$[2].podio[1].participante").value("Beto"))
                .andExpect(jsonPath("$[3].status").value("FUTURO"));

        // O ranking de abril soma só as rodadas 1 e 2; o de só a rodada 2 (abril, mas pedida) também funciona.
        ver(ana, ranking("?periodo=MES-2026-04")).andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo.codigo").value("MES-2026-04"))
                .andExpect(jsonPath("$.rodada").value(2))
                .andExpect(jsonPath("$.rodadas", contains(1, 2)))
                .andExpect(jsonPath("$.linhas[0].participante").value("Ana"))
                .andExpect(jsonPath("$.linhas[0].pontosGeral").value(90.0));
        // Maio ainda sem rodada consolidada: todos com 0.
        ver(ana, ranking("?periodo=MES-2026-05")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(nullValue()))
                .andExpect(jsonPath("$.periodo.status").value("FUTURO"))
                .andExpect(jsonPath("$.linhas[0].pontosGeral").value(0));

        // A rodada 3 consolida: em maio dá Beto, embora a Ana lidere a temporada.
        jdbc.update("UPDATE rodada SET status = 'CONSOLIDADA' WHERE id = ?", r3.getId());
        resultado(timeDaAna, r3, "5.00", "100.00");
        resultado(timeDoBeto, r3, "40.00", "100.00");
        ver(ana, ranking("?periodo=MES-2026-05")).andExpect(jsonPath("$.rodada").value(3))
                .andExpect(jsonPath("$.linhas[0].participante").value("Beto"))
                .andExpect(jsonPath("$.linhas[0].pontosGeral").value(40.0));
        ver(ana, ranking("")).andExpect(jsonPath("$.linhas[0].participante").value("Ana"))
                .andExpect(jsonPath("$.periodo").value(nullValue()));
        ver(ana, ranking("?periodo=TURNO-1")).andExpect(jsonPath("$.linhas[0].pontosGeral").value(95.0));
        // Com uma rodada antiga pedida, as linhas são dela, mas o pódio do turno é o de agora.
        ver(ana, ranking("?periodo=TURNO-1&rodada=1")).andExpect(jsonPath("$.linhas[0].pontosGeral").value(80.0))
                .andExpect(jsonPath("$.periodo.podio[0].pontos").value(95.0));

        // Rodada fora do período e período que não existe: 404.
        ver(ana, ranking("?periodo=MES-2026-05&rodada=1")).andExpect(status().isNotFound());
        ver(ana, ranking("?periodo=TURNO-3")).andExpect(status().isNotFound());
        ver(deFora, periodos()).andExpect(status().isNotFound());

        // Desligar a premiação mensal tira os meses de novo.
        chamar(chefe, put("/api/admin/ligas/" + liga), "{\"nome\": \"Garela\", \"premiacaoMensal\": false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.premiacaoMensal").value(false));
        ver(ana, periodos()).andExpect(jsonPath("$", hasSize(2)));
    }

    // ---------------------------------------------------------------- destaques

    @Test
    void destaquesDaRodada() throws Exception {
        long craque = atleta("Craque");
        long outro = atleta("Outro");
        resultado(timeDaAna, r2, "40.00", "100.00");
        resultado(timeDoBeto, r2, "55.00", "100.00");
        escalar(timeDaAna, r2, craque, outro);
        escalar(timeDoBeto, r2, craque);
        // Time fora da liga não conta.
        Time fora = times.findByUsuarioId(deFora.getId()).orElseThrow();
        escalar(fora, r2, outro);
        resultado(fora, r2, "99.00", "100.00");
        pontuar(craque, r2, "8.50");
        pontuar(outro, r2, "15.00");

        ver(ana, destaques("")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rodada").value(2))
                .andExpect(jsonPath("$.mito.time").value("Time do Beto"))
                .andExpect(jsonPath("$.mito.pontos").value(55.0))
                .andExpect(jsonPath("$.maiorPontuador.apelido").value("Outro"))
                .andExpect(jsonPath("$.maiorPontuador.pontos").value(15.0))
                .andExpect(jsonPath("$.timesEscalados").value(2))
                .andExpect(jsonPath("$.maisEscalados[*].apelido", contains("Craque", "Outro")))
                .andExpect(jsonPath("$.maisEscalados[*].times", contains(2, 1)));
    }

    @Test
    void comOMercadoAbertoNadaDaEscalacaoAlheiaVaza() throws Exception {
        escalar(timeDoBeto, r3, atleta("Segredo"));

        ver(ana, destaques("?rodada=3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.maisEscalados", hasSize(0)))
                .andExpect(jsonPath("$.timesEscalados").value(0))
                .andExpect(jsonPath("$.mito").value(nullValue()));
        ver(ana, "/api/times/" + timeDoBeto.getId() + "/rodadas/3").andExpect(status().isForbidden());

        // No horário do fechamento (mesmo antes de o job mudar o status) a escalação deixa de ser secreta.
        relogio.ajustar(AGORA.plusHours(2));
        ver(ana, destaques("?rodada=3")).andExpect(jsonPath("$.maisEscalados[0].apelido").value("Segredo"))
                .andExpect(jsonPath("$.mito").value(nullValue()))
                .andExpect(jsonPath("$.maiorPontuador").value(nullValue()));
    }

    // ---------------------------------------------------------------- apoio

    private String ranking(String query) {
        return "/api/ligas/" + liga + "/ranking" + query;
    }

    private String periodos() {
        return "/api/ligas/" + liga + "/periodos";
    }

    private void jogo(Rodada rodada, String dataHora) {
        jdbc.update("INSERT INTO partida (rodada_id, clube_casa_id, clube_visitante_id, data_hora) VALUES (?, ?, ?, ?)",
                rodada.getId(), clube(), clube(), OffsetDateTime.parse(dataHora));
    }

    private String destaques(String query) {
        return "/api/ligas/" + liga + "/destaques" + query;
    }

    private ResultActions ver(Usuario usuario, String url) throws Exception {
        return mvc.perform(get(url).with(como(usuario)));
    }

    private ResultActions chamar(Usuario usuario, MockHttpServletRequestBuilder requisicao, String corpo)
            throws Exception {
        requisicao.with(como(usuario)).with(csrf());
        if (corpo != null) {
            requisicao.contentType(MediaType.APPLICATION_JSON).content(corpo);
        }
        return mvc.perform(requisicao);
    }

    private ResultActions entrar(Usuario usuario, String token) throws Exception {
        return chamar(usuario, post("/api/ligas/convites/" + token + "/entrar"), null);
    }

    private void adicionar(Usuario usuario) throws Exception {
        chamar(chefe, post("/api/admin/ligas/" + liga + "/membros"), "{\"usuarioId\": " + usuario.getId() + "}")
                .andExpect(status().isOk());
    }

    /** Gera o link e devolve o token dele. */
    private String gerarConvite() throws Exception {
        String url = json.readTree(chamar(chefe, post("/api/admin/ligas/" + liga + "/convite"), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("url").asText();
        assertThat(url).startsWith("http://localhost/liga/convite/");
        return url.substring(url.lastIndexOf('/') + 1);
    }

    private Usuario usuario(String nome, Papel papel) {
        return usuarios.save(Usuario.doGoogle(nome.toLowerCase().replace(" ", "") + "@liga.test", nome, null, papel));
    }

    private Time time(Usuario usuario, String nome) {
        return times.save(new Time(usuario.getId(), nome, null, AGORA));
    }

    private void resultado(Time time, Rodada rodada, String pontos, String patrimonio) {
        jdbc.update("""
                INSERT INTO time_rodada (time_id, rodada_id, pontos, patrimonio, valor_time) VALUES (?, ?, ?, ?, 0)
                ON CONFLICT (time_id, rodada_id) DO UPDATE SET pontos = EXCLUDED.pontos
                """, time.getId(), rodada.getId(), new BigDecimal(pontos), new BigDecimal(patrimonio));
    }

    private long atleta(String apelido) {
        return jdbc.queryForObject("INSERT INTO atleta (nome, apelido, posicao_id) VALUES (?, ?, 5) RETURNING id",
                Long.class, apelido, apelido);
    }

    private void escalar(Time time, Rodada rodada, long... atletas) {
        Long id = jdbc.queryForObject("""
                INSERT INTO escalacao (time_id, rodada_id, esquema_id, atualizada_em)
                VALUES (?, ?, (SELECT MIN(id) FROM esquema), now()) RETURNING id
                """, Long.class, time.getId(), rodada.getId());
        for (long atleta : atletas) {
            jdbc.update("INSERT INTO escalacao_atleta (escalacao_id, atleta_id, preco_compra) VALUES (?, ?, 5)", id,
                    atleta);
        }
    }

    private void pontuar(long atleta, Rodada rodada, String pontos) {
        long casa = clube();
        long partida = jdbc.queryForObject("""
                INSERT INTO partida (rodada_id, clube_casa_id, clube_visitante_id) VALUES (?, ?, ?) RETURNING id
                """, Long.class, rodada.getId(), casa, clube());
        jdbc.update("""
                INSERT INTO pontuacao_atleta_rodada (rodada_id, atleta_id, partida_id, clube_id, pontos, jogou, parcial,
                    atualizado_em) VALUES (?, ?, ?, ?, ?, TRUE, FALSE, now())
                """, rodada.getId(), atleta, partida, casa, new BigDecimal(pontos));
    }

    private long clube() {
        return jdbc.queryForObject("INSERT INTO clube (nome, abreviacao) VALUES ('Clube', 'CLU') RETURNING id",
                Long.class);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor como(Usuario usuario) {
        return authentication(SessaoUsuarioFilter.autenticar(usuario));
    }
}
