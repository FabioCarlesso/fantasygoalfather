package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.ingestao.QuotaGuard.Prioridade;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Desfalques da liga na temporada pela API-Football: {@code /injuries?league=L&season=S}, uma chamada para a
 * liga inteira, servida do cache bruto enquanto válida ({@code app.api-football.validade.lesoes}, 20 h: uma
 * requisição por rodada, na abertura do mercado). Cada item traz o jogador, o motivo e a partida que ele
 * desfalca.
 */
@Component
public class LesoesApiFootball {

    /**
     * Um desfalque: o jogador {@code idAtleta} fica fora da partida {@code idPartida} (IDs da API-Football).
     *
     * @param tipo "Missing Fixture" (fora) ou "Questionable" (dúvida)
     * @param motivo ex.: "Knee Injury", "Suspended", "Red Card"
     */
    public record Desfalque(String idAtleta, String idPartida, String tipo, String motivo) {

        /** Desfalque por suspensão (cartões), e não por lesão. */
        public boolean suspensao() {
            String m = motivo == null ? "" : motivo.toLowerCase(Locale.ROOT);
            return m.contains("suspen") || m.contains("red card") || m.contains("yellow card");
        }
    }

    private final ApiFootballCliente api;
    private final ApiFootballProperties props;
    private final Duration validade;

    public LesoesApiFootball(ApiFootballCliente api, ApiFootballProperties props,
            @Value("${app.api-football.validade.lesoes:20h}") Duration validade) {
        this.api = api;
        this.props = props;
        this.validade = validade;
    }

    /**
     * Desfalques da temporada {@code temporada} da liga configurada.
     *
     * @throws CotaEsgotadaException se não há cota para a chamada
     * @throws ApiFootballException se a API responde com erro
     */
    public List<Desfalque> desfalques(int temporada) {
        JsonNode corpo = api.get("injuries",
                Map.of("league", String.valueOf(props.liga()), "season", String.valueOf(temporada)),
                validade, Prioridade.SINCRONIZACAO);
        List<Desfalque> desfalques = new ArrayList<>();
        for (JsonNode item : corpo.path("response")) {
            JsonNode jogador = item.path("player");
            JsonNode partida = item.path("fixture");
            if (!jogador.hasNonNull("id") || !partida.hasNonNull("id")) {
                continue;
            }
            desfalques.add(new Desfalque(jogador.path("id").asText(), partida.path("id").asText(),
                    texto(jogador, "type"), texto(jogador, "reason")));
        }
        return desfalques;
    }

    private static String texto(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        return valor.isMissingNode() || valor.isNull() ? null : valor.asText();
    }
}
