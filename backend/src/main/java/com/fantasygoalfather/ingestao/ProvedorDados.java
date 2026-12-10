package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.StatusPartida;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Fonte externa do catálogo (clubes, elencos e tabela), desacoplada do fornecedor. Os IDs devolvidos são
 * os do provedor; a ligação com as entidades internas fica em {@code mapeamento_externo}.
 * <p>
 * Implementações podem lançar {@link CotaEsgotadaException} quando não há cota para buscar o dado: quem
 * chama adia o restante, sem falhar.
 */
public interface ProvedorDados {

    /** Provedor gravado em {@code mapeamento_externo}. */
    Provedor provedor();

    /** Clubes da liga na temporada. */
    List<ClubeExterno> clubes(int temporada);

    /** Elenco atual do clube. */
    List<AtletaExterno> elenco(String idClube);

    /** Todas as partidas da temporada, com data, rodada, status e placar. */
    List<PartidaExterna> partidas(int temporada);

    /** Clube no provedor. {@code abreviacao} tem no máximo 5 caracteres. */
    record ClubeExterno(String id, String nome, String abreviacao, String escudoUrl) {
    }

    /**
     * Atleta no provedor.
     *
     * @param posicao código da posição do jogo (GOL, ZAG, MEI, ATA...), ou nulo se o provedor não informa
     */
    record AtletaExterno(String id, String nome, String posicao, String fotoUrl) {
    }

    /** Partida no provedor. Placar nulo enquanto o jogo não começou. */
    record PartidaExterna(String id, int rodada, ClubeExterno casa, ClubeExterno visitante,
            OffsetDateTime dataHora, StatusPartida status, Integer placarCasa, Integer placarVisitante) {
    }
}
