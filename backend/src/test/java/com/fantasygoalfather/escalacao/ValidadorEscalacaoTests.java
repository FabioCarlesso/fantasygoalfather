package com.fantasygoalfather.escalacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.escalacao.EscalacaoDtos.ErroEscalacao;
import com.fantasygoalfather.escalacao.ValidadorEscalacao.Candidato;
import com.fantasygoalfather.escalacao.ValidadorEscalacao.Pedido;
import com.fantasygoalfather.escalacao.ValidadorEscalacao.Resultado;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Cada regra da escalação, com o código, a vaga e o atleta de cada erro. */
class ValidadorEscalacaoTests {

    private static final BigDecimal CEM = new BigDecimal("100.00");

    /** Vagas do 4-3-3. */
    private static final Map<String, Integer> VAGAS_433 = vagas(1, 2, 2, 3, 3, 1);

    private Map<Long, Candidato> atletas;
    /** Escalação válida no 4-3-3: GOL 1, LAT 2-3, ZAG 4-5, MEI 6-8, ATA 9-11, TEC 12; cada um a C$ 5. */
    private List<Long> time;

    @BeforeEach
    void mercado() {
        atletas = new HashMap<>();
        String[] posicoes = {"GOL", "LAT", "LAT", "ZAG", "ZAG", "MEI", "MEI", "MEI", "ATA", "ATA", "ATA", "TEC"};
        time = new ArrayList<>();
        for (int i = 0; i < posicoes.length; i++) {
            long id = i + 1;
            atletas.put(id, candidato(id, posicoes[i]));
            time.add(id);
        }
        // Reservas do mercado: outro zagueiro (13), outro técnico (14), um atacante caro (15).
        atletas.put(13L, candidato(13L, "ZAG"));
        atletas.put(14L, candidato(14L, "TEC"));
        atletas.put(15L, new Candidato(15L, "Craque", "ATA", true, StatusAtleta.PROVAVEL, new BigDecimal("50.00")));
    }

    @Test
    void escalacaoValidaNaoTemErrosECalculaOCusto() {
        Resultado r = validar("4-3-3", time, 9L);

        assertThat(r.valido()).isTrue();
        assertThat(r.avisos()).isEmpty();
        assertThat(r.custo()).isEqualByComparingTo("60.00");
    }

    @Test
    void esquemaInexistente() {
        Resultado r = ValidadorEscalacao.validar(new Pedido("2-2-6", null, time, 9L), atletas, CEM, false);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga)
                .containsExactly(tuple(RegraEscalacao.ESQUEMA_INVALIDO, null));
    }

    @Test
    void posicaoComAtletaSobrandoEFaltando() {
        // Troca um lateral (3) por um zagueiro (13): falta LAT e sobra o último ZAG enviado (5).
        time.set(2, 13L);

        Resultado r = validar("4-3-3", time, 9L);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "LAT", null),
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "ZAG", 5L));
        assertThat(r.erros().getFirst().mensagem()).isEqualTo("O esquema 4-3-3 tem 2 vaga(s) de LAT; falta(m) 1");
    }

    @Test
    void outroEsquemaMudaAsVagas() {
        // O mesmo time no 3-4-3 (sem laterais) tem 2 LAT sobrando, 1 ZAG e 1 MEI faltando.
        Resultado r = ValidadorEscalacao.validar(new Pedido("3-4-3", vagas(1, 0, 3, 4, 3, 1), time, 9L), atletas,
                CEM, false);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "LAT", 2L),
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "LAT", 3L),
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "ZAG", null),
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "MEI", null));
    }

    @Test
    void exatamenteUmTecnico() {
        List<Long> doisTecnicos = new ArrayList<>(time);
        doisTecnicos.add(14L);
        assertThat(validar("4-3-3", doisTecnicos, 9L).erros())
                .extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.TECNICO_UNICO, "TEC", 14L));

        List<Long> semTecnico = new ArrayList<>(time.subList(0, 11));
        assertThat(validar("4-3-3", semTecnico, 9L).erros())
                .extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.TECNICO_UNICO, "TEC", null));
    }

    @Test
    void atletaRepetido() {
        time.set(4, 4L);

        Resultado r = validar("4-3-3", time, 9L);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(
                        tuple(RegraEscalacao.ATLETA_REPETIDO, "ZAG", 4L),
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "ZAG", null));
    }

    @Test
    void atletaInexistente() {
        time.set(10, 999L);

        assertThat(validar("4-3-3", time, 9L).erros())
                .extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(
                        tuple(RegraEscalacao.ATLETA_INEXISTENTE, null, 999L),
                        tuple(RegraEscalacao.ESQUEMA_POSICAO, "ATA", null));
    }

    @Test
    void atletaSemClubeESemPreco() {
        atletas.put(6L, new Candidato(6L, "Sem Clube", "MEI", false, StatusAtleta.PROVAVEL, new BigDecimal("5.00")));
        atletas.put(7L, new Candidato(7L, "Sem Preço", "MEI", true, StatusAtleta.PROVAVEL, null));

        Resultado r = validar("4-3-3", time, 9L);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(
                        tuple(RegraEscalacao.ATLETA_SEM_CLUBE, "MEI", 6L),
                        tuple(RegraEscalacao.ATLETA_SEM_PRECO, "MEI", 7L));
        assertThat(r.custo()).isEqualByComparingTo("55.00");
    }

    @Test
    void custoAcimaDoPatrimonio() {
        time.set(10, 15L);

        Resultado r = validar("4-3-3", time, 9L);

        assertThat(r.custo()).isEqualByComparingTo("105.00");
        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.PATRIMONIO_INSUFICIENTE, null, null));
        assertThat(r.erros().getFirst().mensagem()).isEqualTo("O time custa C$ 105.00 e o patrimônio é C$ 100.00");

        // Custo igual ao patrimônio é permitido.
        assertThat(ValidadorEscalacao.validar(new Pedido("4-3-3", VAGAS_433, time, 9L), atletas,
                new BigDecimal("105"), false).valido()).isTrue();
    }

    @Test
    void capitaoObrigatorioEntreOsTitularesENaoTecnico() {
        assertThat(validar("4-3-3", time, null).erros()).extracting(ErroEscalacao::codigo)
                .containsExactly(RegraEscalacao.CAPITAO_AUSENTE);
        assertThat(validar("4-3-3", time, 15L).erros())
                .extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.CAPITAO_FORA_DO_TIME, "ATA", 15L));
        assertThat(validar("4-3-3", time, 12L).erros())
                .extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.CAPITAO_TECNICO, "TEC", 12L));
    }

    @Test
    void indisponivelEhAvisoSemABloqueioEErroComEla() {
        atletas.put(9L, new Candidato(9L, "Machucado", "ATA", true, StatusAtleta.CONTUNDIDO, new BigDecimal("5")));
        atletas.put(10L, new Candidato(10L, "Suspenso", "ATA", true, StatusAtleta.SUSPENSO, new BigDecimal("5")));
        atletas.put(11L, new Candidato(11L, "Dúvida", "ATA", true, StatusAtleta.DUVIDA, new BigDecimal("5")));

        Resultado livre = validar("4-3-3", time, 9L);
        assertThat(livre.valido()).isTrue();
        assertThat(livre.avisos()).extracting(ErroEscalacao::codigo, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.ATLETA_INDISPONIVEL, 9L),
                        tuple(RegraEscalacao.ATLETA_INDISPONIVEL, 10L));
        assertThat(livre.avisos().getFirst().mensagem()).isEqualTo("Machucado está contundido: pontua 0 se não jogar");

        Resultado bloqueado = ValidadorEscalacao.validar(new Pedido("4-3-3", VAGAS_433, time, 9L), atletas, CEM, true);
        assertThat(bloqueado.avisos()).isEmpty();
        assertThat(bloqueado.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::vaga, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.ATLETA_INDISPONIVEL, "ATA", 9L),
                        tuple(RegraEscalacao.ATLETA_INDISPONIVEL, "ATA", 10L));
    }

    @Test
    void reuneTodosOsErrosDeUmaVez() {
        Resultado r = ValidadorEscalacao.validar(new Pedido("4-3-3", VAGAS_433, List.of(1L, 1L), 12L), atletas, CEM,
                false);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo).containsExactly(
                RegraEscalacao.ATLETA_REPETIDO,
                RegraEscalacao.ESQUEMA_POSICAO, RegraEscalacao.ESQUEMA_POSICAO, RegraEscalacao.ESQUEMA_POSICAO,
                RegraEscalacao.ESQUEMA_POSICAO, RegraEscalacao.TECNICO_UNICO,
                RegraEscalacao.CAPITAO_FORA_DO_TIME);
    }

    // ---------------------------------------------------------------- reservas (#55)

    @Test
    void reservasValidasNaoEntramNoCusto() {
        atletas.put(16L, new Candidato(16L, "Goleiro reserva", "GOL", true, StatusAtleta.PROVAVEL,
                new BigDecimal("3.00")));
        Resultado r = reservas(List.of(13L, 16L), true);

        assertThat(r.valido()).isTrue();
        assertThat(r.custo()).isEqualByComparingTo("60.00");
    }

    @Test
    void reservaPodeCustarAteOTitularMaisBaratoDaPosicao() {
        // Titulares do ATA custam C$ 5; o craque custa C$ 50.
        Resultado r = reservas(List.of(15L), true);

        assertThat(r.erros()).singleElement().satisfies(e -> {
            assertThat(e.codigo()).isEqualTo(RegraEscalacao.RESERVA_CARO);
            assertThat(e.vaga()).isEqualTo("ATA");
            assertThat(e.atletaId()).isEqualTo(15L);
            assertThat(e.mensagem()).contains("C$ 5.00");
        });
        // Mesmo preço do titular mais barato: vale.
        assertThat(reservas(List.of(13L), true).valido()).isTrue();
    }

    @Test
    void umReservaPorPosicaoSemTecnicoESemRepetirTitular() {
        atletas.put(17L, candidato(17L, "ZAG"));
        Resultado r = reservas(List.of(13L, 17L, 14L, 4L), true);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo, ErroEscalacao::atletaId).containsExactly(
                tuple(RegraEscalacao.RESERVA_POSICAO_REPETIDA, 17L),
                tuple(RegraEscalacao.RESERVA_TECNICO, 14L),
                tuple(RegraEscalacao.ATLETA_REPETIDO, 4L));
    }

    @Test
    void reservaDePosicaoQueOEsquemaNaoTem() {
        // 3-4-3 não tem lateral.
        atletas.put(18L, candidato(18L, "LAT"));
        List<Long> sem = new ArrayList<>(List.of(1L, 4L, 5L, 13L, 6L, 7L, 8L, 2L, 9L, 10L, 11L, 12L));
        atletas.put(2L, candidato(2L, "MEI"));
        Resultado r = ValidadorEscalacao.validar(new Pedido("3-4-3", vagas(1, 0, 3, 4, 3, 1), sem, 9L,
                List.of(18L)), atletas, CEM, false, true);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo).containsExactly(RegraEscalacao.RESERVA_SEM_TITULAR);
    }

    @Test
    void reservasDesligadasNaTemporada() {
        Resultado r = reservas(List.of(13L), false);

        assertThat(r.erros()).extracting(ErroEscalacao::codigo).containsExactly(RegraEscalacao.RESERVAS_DESATIVADAS);
        assertThat(reservas(List.of(), false).valido()).isTrue();
    }

    @Test
    void reservaIndisponivelEhAviso() {
        atletas.put(13L, new Candidato(13L, "Zagueiro machucado", "ZAG", true, StatusAtleta.CONTUNDIDO,
                new BigDecimal("4.00")));
        Resultado r = reservas(List.of(13L), true);

        assertThat(r.valido()).isTrue();
        assertThat(r.avisos()).extracting(ErroEscalacao::codigo, ErroEscalacao::atletaId)
                .containsExactly(tuple(RegraEscalacao.ATLETA_INDISPONIVEL, 13L));
    }

    private Resultado reservas(List<Long> reservas, boolean ligadas) {
        return ValidadorEscalacao.validar(new Pedido("4-3-3", VAGAS_433, time, 9L, reservas), atletas, CEM, false,
                ligadas);
    }

    private Resultado validar(String esquema, List<Long> ids, Long capitao) {
        return ValidadorEscalacao.validar(new Pedido(esquema, VAGAS_433, ids, capitao), atletas, CEM, false);
    }

    private static Candidato candidato(long id, String posicao) {
        return new Candidato(id, posicao + " " + id, posicao, true, StatusAtleta.PROVAVEL, new BigDecimal("5.00"));
    }

    private static Map<String, Integer> vagas(int gol, int lat, int zag, int mei, int ata, int tec) {
        Map<String, Integer> vagas = new LinkedHashMap<>();
        vagas.put("GOL", gol);
        vagas.put("LAT", lat);
        vagas.put("ZAG", zag);
        vagas.put("MEI", mei);
        vagas.put("ATA", ata);
        vagas.put("TEC", tec);
        return vagas;
    }
}
