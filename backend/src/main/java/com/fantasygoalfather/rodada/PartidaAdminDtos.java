package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.rodada.CicloRepositorio.ClubeInfo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Representações da partida no painel do ADMIN. Os limites numéricos só barram erro de digitação. */
public final class PartidaAdminDtos {

    private PartidaAdminDtos() {
    }

    /** Clube da partida. */
    public record ClubePartidaDto(long id, String nome, String abreviacao) {

        static ClubePartidaDto de(ClubeInfo clube) {
            return new ClubePartidaDto(clube.id(), clube.nome(), clube.abreviacao());
        }
    }

    /**
     * Partida com a grade atletas × scouts.
     *
     * @param situacao PRONTA, FORA_DA_JANELA, NAO_ENCERRADA ou AGUARDANDO_SCOUTS
     * @param naApi tem ID na API-Football (sem ele, resultado e scouts só vêm do ADMIN)
     * @param resultadoManual status e placar definidos pelo ADMIN: a sincronização não os altera
     * @param scoutsManuais dada como pronta só com dados manuais: a API não é usada
     */
    public record PartidaAdminDto(long id, int temporada, int rodada, StatusRodada statusRodada, Instant dataHora,
            StatusPartida status, ClubePartidaDto casa, ClubePartidaDto visitante, Integer placarCasa,
            Integer placarVisitante, String situacao, boolean naApi, boolean resultadoManual, boolean scoutsManuais,
            List<AtletaPartidaDto> atletas) {
    }

    /**
     * Linha da grade: quem está num dos clubes ou já tem participação na partida.
     *
     * @param entrouEmCampo nulo se o atleta não tem participação gravada
     * @param manuais códigos com correção do ADMIN
     */
    public record AtletaPartidaDto(long id, String apelido, String posicao, Long clubeId, Boolean entrouEmCampo,
            Integer minutos, Map<String, Integer> scouts, Set<String> manuais, boolean participacaoManual) {
    }

    /**
     * Resultado definido pelo ADMIN. ENCERRADA exige o placar; ADIADA, CANCELADA e AGENDADA o apagam.
     *
     * @param dataHora nova data (jogo remarcado); nula mantém a atual
     */
    public record ResultadoRequest(@NotNull StatusPartida status, @Min(0) @Max(99) Integer placarCasa,
            @Min(0) @Max(99) Integer placarVisitante, Instant dataHora) {
    }

    public record ScoutsRequest(@NotEmpty @Valid List<ScoutsAtletaRequest> atletas) {
    }

    /** Scouts de um atleta: o que vier vira MANUAL (0 zera o valor da API); o que faltar fica como está. */
    public record ScoutsAtletaRequest(@NotNull Long atletaId, Boolean entrouEmCampo, @Min(0) @Max(150) Integer minutos,
            Map<String, @NotNull @Min(0) @Max(99) Integer> scouts) {
    }
}
