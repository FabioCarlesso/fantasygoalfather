package com.fantasygoalfather.liga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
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
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

/** Mata-mata (#29) contra um Postgres real: vagas pelo convite, sorteio, travas e as 3 fases de uma chave de 8. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RelogioDeTeste.Config.class})
@ActiveProfiles("test")
class MataMataApiTests {

    private static final OffsetDateTime AGORA = OffsetDateTime.parse("2027-01-27T12:00:00Z");
    private static final String ADMIN = "/api/admin/ligas";
    private static final String OITO_VAGAS_RANKING = """
            {"nome": "Mata-mata", "tipo": "MATA_MATA", "vagas": 8, "rodadaInicial": 1, "chaveamento": "RANKING"}
            """;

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
    /** Os 8 jogadores, A a H; os times se chamam "Time A" a "Time H". */
    private final Map<String, Usuario> jogadores = new LinkedHashMap<>();
    private final Map<String, Time> timesDe = new LinkedHashMap<>();
    private Usuario nono;
    private Temporada temporada;
    private Rodada r1;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE liga, liga_membro, mata_mata, mata_mata_vaga, time_rodada, escalacao_atleta, escalacao,"
                + " time, rodada CASCADE");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@mata.test'");
        relogio.ajustar(AGORA);
    }

    @BeforeEach
    void cenario() {
        chefe = usuario("Chefe", Papel.ADMIN);
        for (String letra : List.of("A", "B", "C", "D", "E", "F", "G", "H")) {
            Usuario u = usuario("Jogador " + letra, Papel.USER);
            jogadores.put(letra, u);
            timesDe.put(letra, times.save(new Time(u.getId(), "Time " + letra, null, AGORA)));
        }
        nono = usuario("Nono", Papel.USER);
        temporada = temporadas.findByAtualTrue().orElseThrow();
        r1 = rodadas.save(new Rodada(temporada, 1, StatusRodada.ABERTO, AGORA.plusHours(2)));
    }

    @Test
    void criacaoValidaAsOpcoesESoOAdminCria() throws Exception {
        chamar(chefe, post(ADMIN), "{\"nome\": \"X\", \"tipo\": \"MATA_MATA\", \"vagas\": 6, \"rodadaInicial\": 1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("4, 8, 16 ou 32")));
        // 8 vagas são 3 fases: começando na 37, a final cairia na 39.
        chamar(chefe, post(ADMIN), "{\"nome\": \"X\", \"tipo\": \"MATA_MATA\", \"vagas\": 8, \"rodadaInicial\": 37}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("de 1 a 36")));
        chamar(jogadores.get("A"), post(ADMIN), OITO_VAGAS_RANKING).andExpect(status().isForbidden());

        // Quem cria o mata-mata não ocupa vaga; o desempate padrão é pontos na temporada e depois patrimônio.
        chamar(chefe, post(ADMIN), OITO_VAGAS_RANKING)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("MATA_MATA"))
                .andExpect(jsonPath("$.membros").value(0))
                .andExpect(jsonPath("$.mataMata.vagas").value(8))
                .andExpect(jsonPath("$.mataMata.rodadaInicial").value(1))
                .andExpect(jsonPath("$.mataMata.chaveamento").value("RANKING"))
                .andExpect(jsonPath("$.mataMata.desempate", contains("PONTOS_TEMPORADA", "PATRIMONIO")))
                .andExpect(jsonPath("$.mataMata.sorteado").value(false));
    }

    @Test
    void vagasSaoDeQuemAceitaPrimeiroEOSorteioSoComTodas() throws Exception {
        long liga = criar(OITO_VAGAS_RANKING);
        String token = convite(liga);
        List<Usuario> oito = new ArrayList<>(jogadores.values());
        for (Usuario u : oito.subList(0, 7)) {
            entrar(u, token).andExpect(status().isOk());
        }
        chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("faltam 1")));
        mvc.perform(get("/api/ligas/convites/" + token).with(como(nono)))
                .andExpect(jsonPath("$.vagas").value(8))
                .andExpect(jsonPath("$.membros").value(7));
        // Antes do sorteio a chave mostra os inscritos, por ordem de entrada.
        ver(oito.getFirst(), "/api/ligas/" + liga + "/mata-mata")
                .andExpect(jsonPath("$.sorteado").value(false))
                .andExpect(jsonPath("$.inscritos", hasSize(7)))
                .andExpect(jsonPath("$.inscritos[0].participante").value("Jogador A"))
                .andExpect(jsonPath("$.inscritos[0].eu").value(true));

        entrar(oito.get(7), token).andExpect(status().isOk());
        entrar(nono, token).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("já está completo")));
        // Quem já está dentro pode abrir o link de novo, e o ADMIN também não passa do limite.
        entrar(oito.getFirst(), token).andExpect(status().isOk());
        chamar(chefe, post(ADMIN + "/" + liga + "/membros"), "{\"usuarioId\": " + nono.getId() + "}")
                .andExpect(status().isConflict());
        // Não dá para ter menos vagas que membros.
        chamar(chefe, put(ADMIN + "/" + liga), OITO_VAGAS_RANKING.replace("\"vagas\": 8", "\"vagas\": 4"))
                .andExpect(status().isConflict());
    }

    @Test
    void oitoTimesJogamTresFasesAteOCampeao() throws Exception {
        long liga = criar(OITO_VAGAS_RANKING);
        encher(liga);

        // Ranking com todos em 0 e o mesmo patrimônio: sementes pelo nome do time (A = 1 ... H = 8).
        // Chave: A x H, D x E, B x G, C x F.
        chamar(jogadores.get("A"), post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null)
                .andExpect(status().isForbidden());
        chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sorteado").value(true))
                .andExpect(jsonPath("$.fases", hasSize(3)))
                .andExpect(jsonPath("$.fases[*].rodada", contains(1, 2, 3)))
                .andExpect(jsonPath("$.fases[0].status").value("ABERTO"))
                .andExpect(jsonPath("$.fases[0].confrontos[*].a.time", contains("Time A", "Time D", "Time B",
                        "Time C")))
                .andExpect(jsonPath("$.fases[0].confrontos[*].b.time", contains("Time H", "Time E", "Time G",
                        "Time F")))
                .andExpect(jsonPath("$.fases[0].confrontos[0].a.semente").value(1))
                .andExpect(jsonPath("$.fases[0].confrontos[0].vencedor").value(nullValue()))
                .andExpect(jsonPath("$.fases[1].confrontos[0].a").value(nullValue()))
                .andExpect(jsonPath("$.campeao").value(nullValue()));

        // Rodada 1: A 50 x 40 H; D 30 x 30 E (patrimônio: D 105, E 100); B escalou e fez 0, G não escalou;
        // C 20 x 25 F.
        rodada(r1, Map.of("A", "50", "H", "40", "D", "30", "E", "30", "B", "0", "C", "20", "F", "25"));
        patrimonio("D", r1, "105");
        // Rodada 2: A 60 x 70 D; B 40 x 30 F. Rodada 3 (final): D 80 x 90 B.
        Rodada r2 = rodadas.save(new Rodada(temporada, 2, StatusRodada.CONSOLIDADA, AGORA.plusDays(7)));
        rodada(r2, Map.of("A", "60", "D", "70", "B", "40", "F", "30"));

        String meio = ver(jogadores.get("B"), "/api/ligas/" + liga + "/mata-mata")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fases[0].confrontos[0].motivo").value("PONTOS"))
                .andExpect(jsonPath("$.fases[0].confrontos[1].motivo").value("DESEMPATE"))
                .andExpect(jsonPath("$.fases[0].confrontos[1].criterio").value("PATRIMONIO"))
                .andExpect(jsonPath("$.fases[0].confrontos[2].motivo").value("NAO_ESCALOU"))
                .andExpect(jsonPath("$.fases[0].confrontos[2].b.escalou").value(false))
                .andExpect(jsonPath("$.fases[1].confrontos[*].a.time", contains("Time A", "Time B")))
                .andExpect(jsonPath("$.fases[1].confrontos[*].b.time", contains("Time D", "Time F")))
                .andExpect(jsonPath("$.fases[2].confrontos[0].a.time").value("Time D"))
                .andExpect(jsonPath("$.fases[2].confrontos[0].b.time").value("Time B"))
                .andExpect(jsonPath("$.fases[2].confrontos[0].a.pontos").value(nullValue()))
                .andExpect(jsonPath("$.fases[2].status").value(nullValue()))
                .andExpect(jsonPath("$.campeao").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(vencedores(meio, 0)).containsExactly("A", "D", "B", "F");
        assertThat(vencedores(meio, 1)).containsExactly("D", "B");

        Rodada r3 = rodadas.save(new Rodada(temporada, 3, StatusRodada.CONSOLIDADA, AGORA.plusDays(14)));
        rodada(r3, Map.of("D", "80", "B", "90"));
        ver(jogadores.get("B"), "/api/ligas/" + liga + "/mata-mata")
                .andExpect(jsonPath("$.fases[2].confrontos[0].vencedor").value(jogadores.get("B").getId()))
                .andExpect(jsonPath("$.campeao.time").value("Time B"))
                .andExpect(jsonPath("$.campeao.semente").value(2))
                .andExpect(jsonPath("$.campeao.eu").value(true));
    }

    @Test
    void depoisDoSorteioMembrosEOpcoesFicamTravados() throws Exception {
        long liga = criar(OITO_VAGAS_RANKING);
        encher(liga);
        chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null).andExpect(status().isOk());

        chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null).andExpect(status().isConflict());
        chamar(chefe, delete(ADMIN + "/" + liga + "/membros/" + jogadores.get("A").getId()), null)
                .andExpect(status().isConflict());
        chamar(chefe, put(ADMIN + "/" + liga), OITO_VAGAS_RANKING.replace("\"rodadaInicial\": 1",
                "\"rodadaInicial\": 2")).andExpect(status().isConflict());
        // Só o nome muda.
        chamar(chefe, put(ADMIN + "/" + liga), OITO_VAGAS_RANKING.replace("Mata-mata", "Copa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Copa"))
                .andExpect(jsonPath("$.mataMata.sorteado").value(true));
    }

    @Test
    void sorteioAleatorioUsaTodosEExigeARodadaInicialAberta() throws Exception {
        long liga = criar(OITO_VAGAS_RANKING.replace("RANKING", "ALEATORIO"));
        encher(liga);
        // O mercado da rodada 1 fechou: não dá mais para sortear com ela como inicial.
        relogio.ajustar(AGORA.plusHours(3));
        chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("já fechou")));

        relogio.ajustar(AGORA);
        String corpo = chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode confrontos = json.readTree(corpo).path("fases").path(0).path("confrontos");
        List<String> timesNaChave = new ArrayList<>();
        List<Integer> sementes = new ArrayList<>();
        for (JsonNode c : confrontos) {
            for (String lado : List.of("a", "b")) {
                timesNaChave.add(c.path(lado).path("time").asText());
                sementes.add(c.path(lado).path("semente").asInt());
            }
        }
        assertThat(timesNaChave).containsExactlyInAnyOrderElementsOf(
                timesDe.values().stream().map(Time::getNome).toList());
        // No aleatório, a semente é a ordem do sorteio.
        assertThat(sementes).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
    }

    @Test
    void rodadaInicialForaDoCalendarioQueJaPassouNaoSorteia() throws Exception {
        long liga = criar(OITO_VAGAS_RANKING);
        encher(liga);
        // A rodada 1 não está no calendário, mas a 2 já foi consolidada.
        jdbc.update("DELETE FROM rodada WHERE id = ?", r1.getId());
        rodadas.save(new Rodada(temporada, 2, StatusRodada.CONSOLIDADA, AGORA.minusDays(1)));
        chamar(chefe, post(ADMIN + "/" + liga + "/mata-mata/sorteio"), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("já fechou")));
    }

    @Test
    void chaveSoParaMembroOuAdminESoEmMataMata() throws Exception {
        long liga = criar(OITO_VAGAS_RANKING);
        ver(nono, "/api/ligas/" + liga + "/mata-mata").andExpect(status().isNotFound());
        ver(chefe, "/api/ligas/" + liga + "/mata-mata").andExpect(status().isOk());

        long pontosCorridos = criar("{\"nome\": \"Garela\"}");
        ver(chefe, "/api/ligas/" + pontosCorridos + "/mata-mata").andExpect(status().isNotFound());
        chamar(chefe, post(ADMIN + "/" + pontosCorridos + "/mata-mata/sorteio"), null)
                .andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------- apoio

    private long criar(String corpo) throws Exception {
        String resposta = chamar(chefe, post(ADMIN), corpo).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return json.readTree(resposta).path("id").asLong();
    }

    /** Os 8 jogadores entram pelo link. */
    private void encher(long liga) throws Exception {
        String token = convite(liga);
        for (Usuario u : jogadores.values()) {
            entrar(u, token).andExpect(status().isOk());
        }
    }

    private String convite(long liga) throws Exception {
        String url = json.readTree(chamar(chefe, post(ADMIN + "/" + liga + "/convite"), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("url").asText();
        return url.substring(url.lastIndexOf('/') + 1);
    }

    /** Consolida a rodada: quem está no mapa escalou e fez esses pontos, com patrimônio 100. */
    private void rodada(Rodada rodada, Map<String, String> pontos) {
        jdbc.update("UPDATE rodada SET status = 'CONSOLIDADA' WHERE id = ?", rodada.getId());
        pontos.forEach((letra, p) -> {
            Time time = timesDe.get(letra);
            jdbc.update("""
                    INSERT INTO escalacao (time_id, rodada_id, esquema_id, atualizada_em)
                    VALUES (?, ?, (SELECT MIN(id) FROM esquema), now())
                    """, time.getId(), rodada.getId());
            jdbc.update("""
                    INSERT INTO time_rodada (time_id, rodada_id, pontos, patrimonio, valor_time)
                    VALUES (?, ?, ?, 100, 0)
                    """, time.getId(), rodada.getId(), new BigDecimal(p));
        });
    }

    private void patrimonio(String letra, Rodada rodada, String valor) {
        jdbc.update("UPDATE time_rodada SET patrimonio = ? WHERE time_id = ? AND rodada_id = ?", new BigDecimal(valor),
                timesDe.get(letra).getId(), rodada.getId());
    }

    /** Letras dos vencedores de uma fase, na ordem dos confrontos. */
    private List<String> vencedores(String corpo, int fase) throws Exception {
        List<String> letras = new ArrayList<>();
        for (JsonNode c : json.readTree(corpo).path("fases").path(fase).path("confrontos")) {
            long vencedor = c.path("vencedor").asLong();
            jogadores.forEach((letra, u) -> {
                if (u.getId() == vencedor) {
                    letras.add(letra);
                }
            });
        }
        return letras;
    }

    private ResultActions ver(Usuario usuario, String url) throws Exception {
        return mvc.perform(get(url).with(como(usuario)));
    }

    private ResultActions entrar(Usuario usuario, String token) throws Exception {
        return chamar(usuario, post("/api/ligas/convites/" + token + "/entrar"), null);
    }

    private ResultActions chamar(Usuario usuario, MockHttpServletRequestBuilder requisicao, String corpo)
            throws Exception {
        requisicao.with(como(usuario)).with(csrf());
        if (corpo != null) {
            requisicao.contentType(MediaType.APPLICATION_JSON).content(corpo);
        }
        return mvc.perform(requisicao);
    }

    private Usuario usuario(String nome, Papel papel) {
        return usuarios.save(Usuario.doGoogle(nome.toLowerCase().replace(" ", "") + "@mata.test", nome, null, papel));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor como(Usuario usuario) {
        return authentication(SessaoUsuarioFilter.autenticar(usuario));
    }
}
