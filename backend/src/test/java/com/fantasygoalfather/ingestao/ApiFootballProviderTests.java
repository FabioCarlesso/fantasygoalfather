package com.fantasygoalfather.ingestao;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.catalogo.StatusPartida;
import java.time.Duration;
import java.time.MonthDay;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Conversões da API-Football que não dependem de banco. */
class ApiFootballProviderTests {

    @ParameterizedTest
    @CsvSource({
        "TBD, AGENDADA", "NS, AGENDADA",
        "1H, EM_ANDAMENTO", "HT, EM_ANDAMENTO", "2H, EM_ANDAMENTO", "ET, EM_ANDAMENTO", "BT, EM_ANDAMENTO",
        "P, EM_ANDAMENTO", "SUSP, EM_ANDAMENTO", "INT, EM_ANDAMENTO", "LIVE, EM_ANDAMENTO",
        "FT, ENCERRADA", "AET, ENCERRADA", "PEN, ENCERRADA", "AWD, ENCERRADA", "WO, ENCERRADA",
        "PST, ADIADA",
        "CANC, CANCELADA", "ABD, CANCELADA",
        "XYZ, AGENDADA"
    })
    void converteStatusDaPartida(String curto, StatusPartida esperado) {
        assertThat(ApiFootballProvider.status(curto)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @CsvSource({
        "Goalkeeper, GOL", "Defender, ZAG", "Midfielder, MEI", "Attacker, ATA",
        "G, GOL", "D, ZAG", "M, MEI", "F, ATA"
    })
    void convertePosicaoProvisoria(String api, String esperado) {
        assertThat(ApiFootballProvider.posicao(api)).isEqualTo(esperado);
    }

    @Test
    void posicaoDesconhecidaFicaNula() {
        assertThat(ApiFootballProvider.posicao(null)).isNull();
        assertThat(ApiFootballProvider.posicao("Coach")).isNull();
    }

    @Test
    void abreviacaoUsaOCodigoOuONome() {
        assertThat(ApiFootballProvider.abreviacao("fla", "Flamengo")).isEqualTo("FLA");
        assertThat(ApiFootballProvider.abreviacao("ABCDEFG", "X")).isEqualTo("ABCDE");
        assertThat(ApiFootballProvider.abreviacao(null, "Grêmio")).isEqualTo("GRE");
        assertThat(ApiFootballProvider.abreviacao(" ", "São Paulo")).isEqualTo("SAO");
    }

    @Test
    void elencosValemMenosNaJanelaDeTransferencias() {
        ApiFootballProperties.Validade validade = new ApiFootballProperties.Validade(Duration.ofDays(365),
                Duration.ofHours(20), Duration.ofDays(7), Duration.ofHours(20), List.of("01-01/03-31", "12-20/01-10"));

        assertThat(validade.elencosEm(MonthDay.of(2, 15))).isEqualTo(Duration.ofHours(20));
        assertThat(validade.elencosEm(MonthDay.of(3, 31))).isEqualTo(Duration.ofHours(20));
        assertThat(validade.elencosEm(MonthDay.of(12, 25))).isEqualTo(Duration.ofHours(20));
        assertThat(validade.elencosEm(MonthDay.of(5, 10))).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void chaveDoCacheIndependeDaOrdemDosParametros() {
        Map<String, String> parametros = new LinkedHashMap<>();
        parametros.put("season", "2024");
        parametros.put("league", "71");
        assertThat(ApiFootballCliente.canonico(parametros)).isEqualTo("league=71&season=2024");
    }
}
