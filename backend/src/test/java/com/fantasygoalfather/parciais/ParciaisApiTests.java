package com.fantasygoalfather.parciais;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.SessaoUsuarioFilter;
import com.fantasygoalfather.conta.Usuario;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fantasygoalfather.escalacao.RelogioDeTeste;
import com.fantasygoalfather.escalacao.Time;
import com.fantasygoalfather.escalacao.TimeRepository;
import com.fantasygoalfather.ingestao.ApiFootballFalso;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService;
import com.fantasygoalfather.rodada.CicloRodadaService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Parciais ao longo de uma rodada simulada, com o ciclo real (#18) contra um Postgres real: dois jogos, com os
 * scouts lançados como correção do ADMIN (as partidas não têm ID na API-Football).
 */
@SpringBootTest(properties = "app.parciais.cache=0s")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RelogioDeTeste.Config.class, ApiFootballFalso.Config.class})
@ActiveProfiles("test")
class ParciaisApiTests {

    private static final OffsetDateTime JOGO1 = OffsetDateTime.parse("2027-01-30T19:00:00Z");
    private static final OffsetDateTime JOGO2 = JOGO1.plusHours(2);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private RelogioDeTeste relogio;

    @Autowired
    private CicloRodadaService ciclo;

    @Autowired
    private IngestaoScoutsService scouts;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private TimeRepository times;

    private Usuario ana;
    private Usuario beto;
    private Usuario semTime;
    private Time timeDaAna;
    private Time timeDoBeto;
    private long r1;
    private long partida1;
    private long partida2;
    private long atacante;
    private long goleiro;
    private long reserva;
    private long semPreco;
    private long tecnico;
    private long visitante;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE liga, liga_membro, time_rodada, escalacao_atleta, escalacao, time, atleta_rodada,"
                + " pontuacao_atleta_rodada, partida, atleta, rodada, clube, mapeamento_externo, api_resposta,"
                + " api_cota CASCADE");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@parciais.test'");
        relogio.ajustar(JOGO1.minusDays(2));
    }

    @BeforeEach
    void cenario() {
        ana = usuario("Ana");
        beto = usuario("Beto");
        semTime = usuario("Caio");
        timeDaAna = times.save(new Time(ana.getId(), "Time da Ana", null, relogio.agora()));
        timeDoBeto = times.save(new Time(beto.getId(), "Time do Beto", null, relogio.agora()));
        long liga = jdbc.queryForObject("""
                INSERT INTO liga (nome, tipo, config, criado_em) VALUES ('Garela', 'PONTOS_CORRIDOS', '{}', now())
                RETURNING id
                """, Long.class);
        for (Usuario u : new Usuario[] {ana, beto, semTime}) {
            jdbc.update("INSERT INTO liga_membro (liga_id, usuario_id, entrou_em) VALUES (?, ?, now())", liga,
                    u.getId());
        }

        long[] clubes = {clube("AAA"), clube("BBB"), clube("CCC"), clube("DDD")};
        r1 = rodada(1);
        partida1 = partida(r1, clubes[0], clubes[1], JOGO1);
        partida2 = partida(r1, clubes[2], clubes[3], JOGO2);
        long r2 = rodada(2);
        partida(r2, clubes[0], clubes[2], JOGO1.plusDays(7));
        partida(r2, clubes[1], clubes[3], JOGO1.plusDays(7));

        goleiro = atleta("Goleiro", "GOL", clubes[0]);
        atacante = atleta("Atacante", "ATA", clubes[0]);
        reserva = atleta("Reserva", "MEI", clubes[0]);
        tecnico = atleta("Professor", "TEC", clubes[0]);
        visitante = atleta("Visitante", "ATA", clubes[2]);
        semPreco = atleta("Sem Preço", "ZAG", clubes[0]);
        jdbc.update("INSERT INTO atleta_rodada (atleta_id, rodada_id, preco) SELECT id, ?, 5 FROM atleta WHERE id <> ?",
                r1, semPreco);
        escalar(timeDaAna, atacante, goleiro, atacante, reserva, tecnico, visitante, semPreco);
        escalar(timeDoBeto, null, goleiro, visitante);
    }

    @Test
    void asParciaisMudamACadaCicloETerminamIguaisAosPontosConsolidados() throws Exception {
        // 1ª rodada com o mercado aberto: nada a mostrar, nem escalação de ninguém.
        JsonNode aberto = ver(ana, "/api/parciais");
        assertThat(aberto.at("/rodada/rodada").isNull()).isTrue();
        assertThat(aberto.at("/rodada/emAndamento").asBoolean()).isFalse();
        assertThat(aberto.path("meuTime").isNull()).isTrue();
        assertThat(aberto.path("liga").isNull()).isTrue();
        assertThat(ver(ana, "/api/parciais/times/" + timeDoBeto.getId()).path("time").isNull()).isTrue();
        assertThat(ver(ana, "/api/parciais/atletas").path("atletas")).isEmpty();

        // Mercado fechado: a rodada está em andamento, todos com 0.
        relogio.ajustar(JOGO1.minusSeconds(30));
        ciclo.avancar(false);
        JsonNode fechado = ver(ana, "/api/parciais");
        assertThat(fechado.at("/rodada/status").asText()).isEqualTo("FECHADO");
        assertThat(fechado.at("/rodada/emAndamento").asBoolean()).isTrue();
        assertPontos(fechado.at("/meuTime/pontos"), "0");
        assertThat(situacao(fechado, atacante)).isEqualTo("NAO_JOGOU_AINDA");
        assertThat(fechado.at("/liga/linhas")).hasSize(3);

        // 1º jogo rolando.
        relogio.ajustar(JOGO1.plusHours(1));
        ciclo.avancar(false);
        assertThat(statusDaRodada(1)).isEqualTo(StatusRodada.EM_APURACAO);
        assertThat(situacao(ver(ana, "/api/parciais"), atacante)).isEqualTo("JOGANDO");
        assertThat(situacao(ver(ana, "/api/parciais"), visitante)).isEqualTo("NAO_JOGOU_AINDA");

        // 1º ciclo: 1º jogo encerrado (2 x 0), com scouts.
        encerrar(partida1, 2, 0);
        assertThat(situacao(ver(ana, "/api/parciais"), atacante)).isEqualTo("AGUARDANDO_SCOUTS");
        scouts.corrigirManual(partida1, atacante, Map.of("G", 2, "CA", 1), true, 90);
        scouts.corrigirManual(partida1, goleiro, Map.of("DE", 3), true, 90);
        scouts.corrigirManual(partida1, semPreco, Map.of("DS", 4), true, 90);
        ciclo.apurarAgora(null, 1);
        JsonNode ciclo1 = ver(ana, "/api/parciais");
        BigDecimal pontos1 = ciclo1.at("/meuTime/pontos").decimalValue();
        assertThat(pontos1).isPositive();
        assertThat(ciclo1.at("/rodada/atualizadoEm").isNull()).isFalse();
        assertThat(situacao(ciclo1, atacante)).isEqualTo("JOGOU");
        assertThat(situacao(ciclo1, reserva)).isEqualTo("NAO_ENTROU");
        assertThat(situacao(ciclo1, tecnico)).isEqualTo("JOGOU");
        // Capitão: pontos próprios e, no time, multiplicados; scouts somam os pontos dele.
        JsonNode capitao = atleta(ciclo1, atacante);
        assertThat(capitao.path("capitao").asBoolean()).isTrue();
        assertPontos(capitao.path("pontosNoTime"),
                capitao.path("pontos").decimalValue().multiply(new BigDecimal("1.5")).toPlainString());
        BigDecimal soma = BigDecimal.ZERO;
        for (JsonNode s : capitao.path("scouts")) {
            soma = soma.add(s.path("pontos").decimalValue());
        }
        assertPontos(capitao.path("pontos"), soma.toPlainString());
        assertThat(capitao.at("/scouts/0/codigo").asText()).isEqualTo("G");
        assertThat(capitao.at("/scouts/0/quantidade").asInt()).isEqualTo(2);
        assertThat(capitao.at("/scouts/1/pontos").decimalValue()).isNegative();
        assertThat(atleta(ciclo1, tecnico).at("/scouts/0/codigo").asText()).isEqualTo("V");
        // O total é a soma do que cada atleta dá ao time; sem preço na rodada vale 0, como na consolidação.
        assertPontos(atleta(ciclo1, semPreco).path("pontos"), "0");
        assertSomaDoTime(ciclo1);

        // 2º ciclo: o 2º jogo muda a parcial.
        relogio.ajustar(JOGO2.plusHours(1).plusMinutes(50));
        encerrar(partida2, 1, 1);
        scouts.corrigirManual(partida2, visitante, Map.of("A", 1, "FC", 2), true, 60);
        ciclo.apurarAgora(null, 1);
        JsonNode ciclo2 = ver(ana, "/api/parciais");
        BigDecimal pontos2 = ciclo2.at("/meuTime/pontos").decimalValue();
        assertThat(pontos2).isNotEqualByComparingTo(pontos1);
        assertSomaDoTime(ciclo2);

        // 3º ciclo: uma correção de scout também muda.
        scouts.corrigirManual(partida2, visitante, Map.of("CV", 1), true, 60);
        ciclo.apurarAgora(null, 1);
        JsonNode ultima = ver(ana, "/api/parciais");
        BigDecimal pontos3 = ultima.at("/meuTime/pontos").decimalValue();
        assertThat(pontos3).isNotEqualByComparingTo(pontos2);

        // Time de outro participante e a liga, na mesma parcial.
        JsonNode doBeto = ver(ana, "/api/parciais/times/" + timeDoBeto.getId());
        assertPontos(linha(ultima, ana).path("pontosRodada"), pontos3.toPlainString());
        assertPontos(linha(ultima, beto).path("pontosRodada"), doBeto.at("/time/pontos").asText());
        assertPontos(linha(ultima, semTime).path("pontosRodada"), "0");

        // Consolida: os pontos finais são exatamente os da última parcial.
        ciclo.avancar(true);
        assertThat(statusDaRodada(1)).isEqualTo(StatusRodada.CONSOLIDADA);
        assertPontos(pontosGravados(timeDaAna), pontos3);
        assertPontos(pontosGravados(timeDoBeto), doBeto.at("/time/pontos").decimalValue());

        // Rodada 2 aberta: as parciais mostram a 1, consolidada, e nunca a escalação da 2.
        assertThat(statusDaRodada(2)).isEqualTo(StatusRodada.ABERTO);
        JsonNode depois = ver(ana, "/api/parciais");
        assertThat(depois.at("/rodada/rodada").asInt()).isEqualTo(1);
        assertThat(depois.at("/rodada/status").asText()).isEqualTo("CONSOLIDADA");
        assertThat(depois.at("/rodada/emAndamento").asBoolean()).isFalse();
        assertPontos(depois.at("/meuTime/pontos"), pontos3.toPlainString());
        assertPontos(linha(depois, ana).path("pontosGeral"), pontos3.toPlainString());
        assertThat(ver(ana, "/api/parciais/times/" + timeDoBeto.getId()).at("/rodada/rodada").asInt()).isEqualTo(1);
    }

    @Test
    void reservaQueJogouEntraNoLugarDoTitularQueNaoEntrouNaParcialENaConsolidacao() throws Exception {
        // Banco da Ana: um meia do mesmo clube. O titular "Reserva" (meia) não entra em campo.
        long banco = atleta("Banco", "MEI", jdbc.queryForObject("SELECT clube_id FROM atleta WHERE id = ?",
                Long.class, reserva));
        jdbc.update("INSERT INTO atleta_rodada (atleta_id, rodada_id, preco) VALUES (?, ?, 3)", banco, r1);
        jdbc.update("""
                INSERT INTO escalacao_reserva (escalacao_id, atleta_id)
                SELECT id, ? FROM escalacao WHERE time_id = ? AND rodada_id = ?
                """, banco, timeDaAna.getId(), r1);

        relogio.ajustar(JOGO1.plusHours(1));
        ciclo.avancar(false);
        encerrar(partida1, 2, 0);
        scouts.corrigirManual(partida1, atacante, Map.of("G", 1), true, 90);
        scouts.corrigirManual(partida1, banco, Map.of("A", 1, "FS", 2), true, 30);
        ciclo.apurarAgora(null, 1);

        JsonNode parcial = ver(ana, "/api/parciais");
        assertThat(situacao(parcial, reserva)).isEqualTo("NAO_ENTROU");
        assertThat(parcial.at("/meuTime/reservas/0/id").asLong()).isEqualTo(banco);
        assertThat(parcial.at("/meuTime/reservas/0/situacao").asText()).isEqualTo("JOGOU");
        assertThat(parcial.at("/meuTime/substituicoes/0/saiu").asLong()).isEqualTo(reserva);
        assertThat(parcial.at("/meuTime/substituicoes/0/entrou").asLong()).isEqualTo(banco);
        // Pontos = titulares que ficaram + o reserva (6 = assistência 5 + 2 faltas sofridas × 0,5).
        BigDecimal titulares = BigDecimal.ZERO;
        for (JsonNode a : parcial.at("/meuTime/atletas")) {
            titulares = a.path("pontosNoTime").isNull() ? titulares : titulares.add(a.path("pontosNoTime").decimalValue());
        }
        assertPontos(parcial.at("/meuTime/reservas/0/pontos"), "6");
        BigDecimal pontos = parcial.at("/meuTime/pontos").decimalValue();
        assertPontos(pontos, titulares.add(new BigDecimal("6")));
        // A liga usa os mesmos pontos.
        assertPontos(linha(parcial, ana).path("pontosRodada"), pontos.toPlainString());

        // Os outros jogos terminam sem mudar o time da Ana; a consolidação grava o mesmo total e a troca.
        relogio.ajustar(JOGO2.plusHours(3));
        encerrar(partida2, 0, 0);
        scouts.corrigirManual(partida2, visitante, Map.of(), true, 90);
        ciclo.apurarAgora(null, 1);
        BigDecimal antes = ver(ana, "/api/parciais").at("/meuTime/pontos").decimalValue();
        ciclo.avancar(true);
        assertThat(statusDaRodada(1)).isEqualTo(StatusRodada.CONSOLIDADA);
        assertPontos(pontosGravados(timeDaAna), antes);
        // A rodada 2 já abriu e copiou o banco, ainda sem troca.
        assertThat(jdbc.queryForObject("""
                SELECT er.substituiu_id FROM escalacao_reserva er JOIN escalacao e ON e.id = er.escalacao_id
                WHERE er.atleta_id = ? AND e.rodada_id = ?
                """, Long.class, banco, r1)).isEqualTo(reserva);
    }

    @Test
    void reservaDeLuxoEntraNoLugarDoPiorTitularDaPosicaoNaParcialENaConsolidacao() throws Exception {
        // Luxo da Ana: um atacante do clube do Atacante. Os titulares de ATA são o Atacante (capitão) e o Visitante.
        long luxo = atleta("Luxo", "ATA", jdbc.queryForObject("SELECT clube_id FROM atleta WHERE id = ?", Long.class,
                atacante));
        jdbc.update("INSERT INTO atleta_rodada (atleta_id, rodada_id, preco) VALUES (?, ?, 3)", luxo, r1);
        jdbc.update("""
                INSERT INTO escalacao_reserva (escalacao_id, atleta_id, luxo)
                SELECT id, ?, TRUE FROM escalacao WHERE time_id = ? AND rodada_id = ?
                """, luxo, timeDaAna.getId(), r1);

        relogio.ajustar(JOGO1.plusHours(1));
        ciclo.avancar(false);
        encerrar(partida1, 2, 0);
        scouts.corrigirManual(partida1, atacante, Map.of("G", 1), true, 90);
        scouts.corrigirManual(partida1, luxo, Map.of("A", 1), true, 30);
        relogio.ajustar(JOGO2.plusHours(3));
        encerrar(partida2, 0, 0);
        scouts.corrigirManual(partida2, visitante, Map.of(), true, 90);
        ciclo.apurarAgora(null, 1);

        // Todos os ATA jogaram: o luxo (5) entra no lugar do Visitante (0), o pior; o capitão fica.
        JsonNode parcial = ver(ana, "/api/parciais");
        assertThat(parcial.at("/meuTime/substituicoes/0/saiu").asLong()).isEqualTo(visitante);
        assertThat(parcial.at("/meuTime/substituicoes/0/entrou").asLong()).isEqualTo(luxo);
        assertThat(parcial.at("/meuTime/substituicoes/0/luxo").asBoolean()).isTrue();
        BigDecimal pontos = parcial.at("/meuTime/pontos").decimalValue();

        ciclo.avancar(true);
        assertThat(statusDaRodada(1)).isEqualTo(StatusRodada.CONSOLIDADA);
        assertPontos(pontosGravados(timeDaAna), pontos);
        assertThat(jdbc.queryForObject("""
                SELECT er.substituiu_id FROM escalacao_reserva er JOIN escalacao e ON e.id = er.escalacao_id
                WHERE er.atleta_id = ? AND e.rodada_id = ?
                """, Long.class, luxo, r1)).isEqualTo(visitante);
    }

    @Test
    void partidaForaDaJanelaValeZeroComAviso() throws Exception {
        relogio.ajustar(JOGO1.plusMinutes(5));
        ciclo.avancar(false);
        ciclo.avancar(false);
        jdbc.update("UPDATE partida SET data_hora = ?, status = 'ENCERRADA', placar_casa = 1, placar_visitante = 0"
                + " WHERE id = ?", JOGO1.plusDays(20), partida2);
        scouts.corrigirManual(partida2, visitante, Map.of("G", 1), true, 90);
        ciclo.apurarAgora(null, 1);

        JsonNode fora = atleta(ver(ana, "/api/parciais"), visitante);
        assertThat(fora.path("foraDaJanela").asBoolean()).isTrue();
        assertPontos(fora.path("pontos"), "0");
        assertPontos(fora.at("/scouts/0/pontos"), "0");
    }

    @Test
    void cadaUmVeOProprioTimeEQuemNaoTemTimeNaoTemErro() throws Exception {
        mvc.perform(get("/api/parciais")).andExpect(status().isUnauthorized());
        relogio.ajustar(JOGO1);
        // O mercado fecha no horário, mesmo antes de o job mudar o status.
        JsonNode daAna = ver(ana, "/api/parciais");
        assertThat(daAna.at("/rodada/emAndamento").asBoolean()).isTrue();
        assertThat(daAna.at("/meuTime/nome").asText()).isEqualTo("Time da Ana");
        assertThat(ver(beto, "/api/parciais").at("/meuTime/nome").asText()).isEqualTo("Time do Beto");
        JsonNode dele = ver(semTime, "/api/parciais");
        assertThat(dele.path("meuTime").isNull()).isTrue();
        assertThat(linha(dele, semTime).path("eu").asBoolean()).isTrue();
        mvc.perform(get("/api/parciais/times/0").with(authentication(SessaoUsuarioFilter.autenticar(ana))))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/parciais?liga=0").with(authentication(SessaoUsuarioFilter.autenticar(ana))))
                .andExpect(status().isNotFound());

        // Temporada sem rodadas.
        jdbc.execute("TRUNCATE rodada CASCADE");
        assertThat(ver(ana, "/api/parciais").at("/rodada/rodada").isNull()).isTrue();
    }

    // ---------------------------------------------------------------- apoio

    private JsonNode ver(Usuario usuario, String url) throws Exception {
        return json.readTree(mvc.perform(get(url).with(authentication(SessaoUsuarioFilter.autenticar(usuario))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static JsonNode atleta(JsonNode parciais, long id) {
        for (JsonNode a : parciais.at("/meuTime/atletas")) {
            if (a.path("id").asLong() == id) {
                return a;
            }
        }
        throw new AssertionError("Atleta " + id + " fora do time");
    }

    private static String situacao(JsonNode parciais, long atleta) {
        return atleta(parciais, atleta).path("situacao").asText();
    }

    private static JsonNode linha(JsonNode parciais, Usuario usuario) {
        for (JsonNode l : parciais.at("/liga/linhas")) {
            if (l.path("usuarioId").asLong() == usuario.getId()) {
                return l;
            }
        }
        throw new AssertionError(usuario.getNome() + " fora da liga");
    }

    private static void assertSomaDoTime(JsonNode parciais) {
        BigDecimal soma = BigDecimal.ZERO;
        for (JsonNode a : parciais.at("/meuTime/atletas")) {
            soma = a.path("pontosNoTime").isNull() ? soma : soma.add(a.path("pontosNoTime").decimalValue());
        }
        assertPontos(parciais.at("/meuTime/pontos"), soma.toPlainString());
    }

    private static void assertPontos(JsonNode valor, String esperado) {
        assertPontos(valor.decimalValue(), new BigDecimal(esperado));
    }

    private static void assertPontos(BigDecimal valor, BigDecimal esperado) {
        assertThat(valor).isEqualByComparingTo(esperado);
    }

    private BigDecimal pontosGravados(Time time) {
        return jdbc.queryForObject("SELECT pontos FROM time_rodada WHERE time_id = ? AND rodada_id = ?",
                BigDecimal.class, time.getId(), r1);
    }

    private StatusRodada statusDaRodada(int numero) {
        return StatusRodada.valueOf(jdbc.queryForObject("SELECT status FROM rodada WHERE numero = ?", String.class,
                numero));
    }

    private Usuario usuario(String nome) {
        return usuarios.save(Usuario.doGoogle(nome.toLowerCase() + "@parciais.test", nome, null, Papel.USER));
    }

    private long clube(String abreviacao) {
        return jdbc.queryForObject("INSERT INTO clube (nome, abreviacao) VALUES (?, ?) RETURNING id", Long.class,
                "Clube " + abreviacao, abreviacao);
    }

    private long rodada(int numero) {
        return jdbc.queryForObject("""
                INSERT INTO rodada (temporada_id, numero, status)
                VALUES ((SELECT id FROM temporada WHERE atual), ?, 'ABERTO') RETURNING id
                """, Long.class, numero);
    }

    private long partida(long rodada, long casa, long visitante, OffsetDateTime quando) {
        return jdbc.queryForObject("""
                INSERT INTO partida (rodada_id, clube_casa_id, clube_visitante_id, data_hora, status)
                VALUES (?, ?, ?, ?, 'AGENDADA') RETURNING id
                """, Long.class, rodada, casa, visitante, quando);
    }

    private void encerrar(long partida, int casa, int visitante) {
        jdbc.update("UPDATE partida SET status = 'ENCERRADA', placar_casa = ?, placar_visitante = ? WHERE id = ?",
                casa, visitante, partida);
    }

    private long atleta(String apelido, String posicao, long clube) {
        return jdbc.queryForObject("""
                INSERT INTO atleta (nome, apelido, posicao_id, clube_id, status)
                VALUES (?, ?, (SELECT id FROM posicao WHERE codigo = ?), ?, 'PROVAVEL') RETURNING id
                """, Long.class, apelido, apelido, posicao, clube);
    }

    private void escalar(Time time, Long capitao, long... atletas) {
        Long id = jdbc.queryForObject("""
                INSERT INTO escalacao (time_id, rodada_id, esquema_id, capitao_id, atualizada_em)
                VALUES (?, ?, (SELECT MIN(id) FROM esquema), ?, now()) RETURNING id
                """, Long.class, time.getId(), r1, capitao);
        for (long atleta : atletas) {
            jdbc.update("INSERT INTO escalacao_atleta (escalacao_id, atleta_id, preco_compra) VALUES (?, ?, 5)", id,
                    atleta);
        }
    }
}
