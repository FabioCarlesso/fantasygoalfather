package com.fantasygoalfather.escalacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fantasygoalfather.TestcontainersConfiguration;
import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
import com.fantasygoalfather.catalogo.Esquema;
import com.fantasygoalfather.catalogo.EsquemaRepository;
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
import com.fantasygoalfather.mercado.AtletaRodada;
import com.fantasygoalfather.mercado.AtletaRodadaRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Consolidação dos times (pontos, patrimônio e valor) e a cópia da escalação na abertura da rodada. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, RelogioDeTeste.Config.class})
@ActiveProfiles("test")
class CicloTimesEscalacaoTests {

    @Autowired
    private CicloTimesEscalacao ciclo;

    @Autowired
    private TimeService timeService;

    @Autowired
    private JdbcTemplate jdbc;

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
    private EsquemaRepository esquemas;

    @Autowired
    private AtletaRodadaRepository precos;

    @Autowired
    private TimeRepository times;

    @Autowired
    private EscalacaoRepository escalacoes;

    private Rodada r1;
    private Rodada r2;
    private Time timeDaAna;
    private Time timeDoBeto;
    private Atleta atacante;
    private Atleta meia;
    private Atleta tecnico;

    @BeforeEach
    @AfterEach
    void limpar() {
        jdbc.execute("TRUNCATE time_rodada, escalacao_atleta, escalacao, time, atleta_rodada, partida, atleta, rodada,"
                + " clube CASCADE");
        jdbc.update("DELETE FROM usuario WHERE email LIKE '%@ciclo.test'");
    }

    /**
     * Rodada 1 encerrada e rodada 2 com o mercado aberto. A Ana escalou na rodada 1 o atacante (capitão, compra
     * C$ 10, 10 pontos, vale C$ 12 na rodada 2), o meia (compra C$ 5, 4 pontos, vale C$ 4,50) e o técnico
     * (compra C$ 8, sem linha de pontos nem preço na rodada 2). O Beto tem time, mas nunca escalou.
     */
    @BeforeEach
    void cenario() {
        Temporada temporada = temporadas.findByAtualTrue().orElseThrow();
        r1 = rodadas.save(new Rodada(temporada, 1, StatusRodada.EM_APURACAO, null));
        r2 = rodadas.save(new Rodada(temporada, 2, StatusRodada.ABERTO, null));
        Clube clube = clubes.save(new Clube("Flamengo", "FLA", null));
        atacante = atleta("Atacante", "ATA", clube);
        meia = atleta("Meia", "MEI", clube);
        tecnico = atleta("Técnico", "TEC", clube);
        pontos(atacante, r1, "10.00", "10.00");
        pontos(meia, r1, "5.00", "4.00");
        preco(atacante, r2, "12.00");
        preco(meia, r2, "4.50");

        timeDaAna = time("ana@ciclo.test", "Time da Ana");
        timeDoBeto = time("beto@ciclo.test", "Time do Beto");
        escalar(timeDaAna, r1, atacante, Map.of(atacante, "10.00", meia, "5.00", tecnico, "8.00"));
    }

    @Test
    void consolidarGravaPontosPatrimonioEValorDeCadaTime() {
        ciclo.consolidar(r1);

        // Ana: 10 + 4 + 0 (técnico sem pontos) + 10 × 0,5 (capitão) = 19.
        // Patrimônio: 100 + (12 − 10) + (4,50 − 5) + 0 (técnico sem preço novo) = 101,50. Valor: 12 + 4,50 + 8.
        // Beto não escalou: 0 ponto, patrimônio inicial.
        assertThat(resultados()).containsExactly(
                tuple(timeDaAna.getId(), "19.00", "101.50", "24.50"),
                tuple(timeDoBeto.getId(), "0.00", "100.00", "0.00"));
        assertThat(timeService.meu(timeDaAna.getUsuarioId(), null).patrimonio()).isEqualByComparingTo("101.50");
        assertThat(timeService.patrimonioAntes(timeDaAna, rodadas.findById(r2.getId()).orElseThrow()))
                .isEqualByComparingTo("101.50");
    }

    @Test
    void consolidarEhIdempotenteERefazComPontosCorrigidos() {
        ciclo.consolidar(r1);
        ciclo.consolidar(r1);
        assertThat(resultados()).containsExactly(
                tuple(timeDaAna.getId(), "19.00", "101.50", "24.50"),
                tuple(timeDoBeto.getId(), "0.00", "100.00", "0.00"));

        // Correção de scouts: o atacante fez 12, e o técnico passou a ter pontos.
        jdbc.update("UPDATE atleta_rodada SET pontos = 12 WHERE atleta_id = ? AND rodada_id = ?", atacante.getId(),
                r1.getId());
        pontos(tecnico, r1, "8.00", "3.00");
        ciclo.consolidar(r1);

        // 12 + 4 + 3 + 12 × 0,5 = 25; o patrimônio não acumula a valorização duas vezes.
        assertThat(resultados()).containsExactly(
                tuple(timeDaAna.getId(), "25.00", "101.50", "24.50"),
                tuple(timeDoBeto.getId(), "0.00", "100.00", "0.00"));
    }

    @Test
    void consolidarUsaOPatrimonioDaRodadaAnterior() {
        ciclo.consolidar(r1);
        ciclo.abrirRodada(r2);
        // Rodada 2: preços da rodada 3 sobem C$ 1 para o atacante e o meia.
        Rodada r3 = rodadas.save(new Rodada(r1.getTemporada(), 3, StatusRodada.ABERTO, null));
        preco(atacante, r3, "13.00");
        preco(meia, r3, "5.50");

        ciclo.consolidar(r2);

        // Patrimônio 101,50 + 1 + 1 = 103,50; sem pontos na rodada 2, 0 ponto.
        assertThat(jdbc.queryForObject("SELECT patrimonio FROM time_rodada WHERE time_id = ? AND rodada_id = ?",
                BigDecimal.class, timeDaAna.getId(), r2.getId())).isEqualByComparingTo("103.50");
    }

    @Test
    void abrirRodadaRepeteAUltimaEscalacaoDeQuemNaoEscalou() {
        // O meia ficou sem clube e o técnico ficou sem preço: continuam na cópia (pontuam 0 se não jogarem).
        meia.transferirPara(null);
        atletas.save(meia);

        ciclo.abrirRodada(r2);
        ciclo.abrirRodada(r2);

        Escalacao copia = escalacoes.findByTimeIdAndRodadaId(timeDaAna.getId(), r2.getId()).orElseThrow();
        assertThat(copia.isCopiada()).isTrue();
        assertThat(copia.getCapitaoId()).isEqualTo(atacante.getId());
        assertThat(jdbc.queryForObject("SELECT e.codigo FROM esquema e JOIN escalacao x ON x.esquema_id = e.id"
                + " WHERE x.id = ?", String.class, copia.getId())).isEqualTo("4-3-3");
        // Preço de compra: o do mercado da rodada 2; sem preço nela, fica o da escalação anterior.
        assertThat(jdbc.queryForList("""
                SELECT atleta_id, preco_compra FROM escalacao_atleta WHERE escalacao_id = ? ORDER BY preco_compra
                """, copia.getId())).extracting(l -> l.get("atleta_id"), l -> ((BigDecimal) l.get("preco_compra"))
                .toPlainString())
                .containsExactly(tuple(meia.getId(), "4.50"), tuple(tecnico.getId(), "8.00"),
                        tuple(atacante.getId(), "12.00"));
        // Idempotente: uma escalação por time e rodada; o Beto, que nunca escalou, continua sem.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM escalacao WHERE rodada_id = ?", Integer.class,
                r2.getId())).isEqualTo(1);
    }

    @Test
    void abrirRodadaNaoMexeEmQuemJaEscalou() {
        escalar(timeDaAna, r2, meia, Map.of(meia, "4.50"));

        ciclo.abrirRodada(r2);

        Escalacao daRodada = escalacoes.findByTimeIdAndRodadaId(timeDaAna.getId(), r2.getId()).orElseThrow();
        assertThat(daRodada.isCopiada()).isFalse();
        assertThat(daRodada.getCapitaoId()).isEqualTo(meia.getId());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM escalacao_atleta WHERE escalacao_id = ?", Integer.class,
                daRodada.getId())).isEqualTo(1);
    }

    // ---------------------------------------------------------------- apoio

    private List<org.assertj.core.groups.Tuple> resultados() {
        return jdbc.query("""
                SELECT time_id, pontos, patrimonio, valor_time FROM time_rodada WHERE rodada_id = ? ORDER BY time_id
                """, (rs, n) -> tuple(rs.getLong("time_id"), rs.getBigDecimal("pontos").toPlainString(),
                rs.getBigDecimal("patrimonio").toPlainString(), rs.getBigDecimal("valor_time").toPlainString()),
                r1.getId());
    }

    private Atleta atleta(String apelido, String posicao, Clube clube) {
        return atletas.save(new Atleta(apelido, apelido, posicoes.findByCodigo(posicao).orElseThrow(), clube,
                StatusAtleta.PROVAVEL));
    }

    private void preco(Atleta atleta, Rodada rodada, String preco) {
        precos.save(new AtletaRodada(atleta, rodada, new BigDecimal(preco), BigDecimal.ZERO, BigDecimal.ZERO, 0));
    }

    private void pontos(Atleta atleta, Rodada rodada, String preco, String pontos) {
        AtletaRodada linha = new AtletaRodada(atleta, rodada, new BigDecimal(preco), BigDecimal.ZERO, BigDecimal.ZERO,
                0);
        linha.registrarPontos(new BigDecimal(pontos));
        precos.save(linha);
    }

    private Time time(String email, String nome) {
        Usuario usuario = usuarios.save(Usuario.doGoogle(email, nome, null, Papel.USER));
        return times.save(new Time(usuario.getId(), nome, null, OffsetDateTime.now()));
    }

    private void escalar(Time time, Rodada rodada, Atleta capitao, Map<Atleta, String> comprados) {
        Esquema esquema = esquemas.findAll().stream().filter(e -> e.getCodigo().equals("4-3-3")).findFirst()
                .orElseThrow();
        Escalacao escalacao = new Escalacao(time, rodada);
        escalacao.definir(esquema, capitao.getId(), comprados.entrySet().stream()
                .map(e -> new EscalacaoAtleta(e.getKey().getId(), new BigDecimal(e.getValue()))).toList(), false,
                OffsetDateTime.now());
        escalacoes.save(escalacao);
    }
}
