package com.fantasygoalfather.catalogo;

import java.time.OffsetDateTime;

/** Representações das entidades do catálogo expostas pela API. */
public final class CatalogoDtos {

    private CatalogoDtos() {
    }

    public record RodadaDto(Long id, Integer temporada, Integer numero, StatusRodada status,
            OffsetDateTime fechamentoMercado) {

        static RodadaDto de(Rodada rodada) {
            return new RodadaDto(rodada.getId(), rodada.getTemporada().getAno(), rodada.getNumero(),
                    rodada.getStatus(), rodada.getFechamentoMercado());
        }
    }

    public record ClubeDto(Long id, String nome, String abreviacao, String escudoUrl) {

        static ClubeDto de(Clube clube) {
            return clube == null ? null
                    : new ClubeDto(clube.getId(), clube.getNome(), clube.getAbreviacao(), clube.getEscudoUrl());
        }
    }

    public record AtletaDto(Long id, String nome, String apelido, String posicao, ClubeDto clube,
            StatusAtleta status, String fotoUrl) {

        static AtletaDto de(Atleta atleta) {
            return new AtletaDto(atleta.getId(), atleta.getNome(), atleta.getApelido(),
                    atleta.getPosicao().getCodigo(), ClubeDto.de(atleta.getClube()), atleta.getStatus(),
                    atleta.getFotoUrl());
        }
    }

    public record PartidaDto(Long id, Integer rodada, ClubeDto casa, ClubeDto visitante, Integer placarCasa,
            Integer placarVisitante, OffsetDateTime dataHora, StatusPartida status) {

        static PartidaDto de(Partida partida) {
            return new PartidaDto(partida.getId(), partida.getRodada().getNumero(),
                    ClubeDto.de(partida.getClubeCasa()), ClubeDto.de(partida.getClubeVisitante()),
                    partida.getPlacarCasa(), partida.getPlacarVisitante(), partida.getDataHora(),
                    partida.getStatus());
        }
    }
}
