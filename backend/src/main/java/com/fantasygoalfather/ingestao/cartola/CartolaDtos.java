package com.fantasygoalfather.ingestao.cartola;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.ingestao.cartola.AtletaCartola2026.TipoVinculo;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/** Representações da importação e do vínculo com o arquivo do Cartola 2026. */
public final class CartolaDtos {

    private CartolaDtos() {
    }

    /** Resultado de uma importação (ou de uma nova rodada do vínculo automático). */
    public record ResultadoImportacao(int atletasLidos, int novos, int atualizados, int clubesVinculadosAgora,
            int atletasVinculadosAgora, ResumoVinculo resumo) {
    }

    /** Resultado de uma rodada do vínculo automático. */
    public record ResultadoVinculoAutomatico(int clubesVinculadosAgora, int atletasVinculadosAgora,
            ResumoVinculo resumo) {
    }

    /**
     * Números do vínculo. Do lado do Cartola: atletas do arquivo vinculados. Do lado do catálogo: atletas
     * com clube que já têm correspondente no Cartola (critério de aceite: 90% da Série A).
     */
    public record ResumoVinculo(int totalCartola, int vinculados, int automaticos, int manuais, int pendentes,
            double percentualCartola, int atletasCatalogo, int atletasCatalogoVinculados,
            double percentualCatalogo) {
    }

    /** Relatório completo: resumo, clubes e as duas listas de pendentes. */
    public record RelatorioVinculo(ResumoVinculo resumo, List<ClubeVinculoDto> clubes,
            List<PendenteCartolaDto> pendentesCartola, List<AtletaSemVinculoDto> catalogoSemVinculo) {
    }

    public record ClubeVinculoDto(Long clubeCartolaId, String abreviacao, Long clubeId, String clubeNome,
            int atletas, int vinculados) {
    }

    /** Motivo de um atleta do Cartola continuar pendente. */
    public enum MotivoPendencia {
        /** O clube do Cartola não tem correspondente no catálogo (vincule o clube primeiro). */
        CLUBE_SEM_VINCULO,
        /** Nenhum atleta do clube casou pelo nome, ou mais de um casou. */
        SEM_CORRESPONDENTE
    }

    public record PendenteCartolaDto(Long cartolaId, String apelido, String nome, String clubeAbreviacao,
            String posicao, BigDecimal preco, BigDecimal media, Integer jogos, MotivoPendencia motivo) {
    }

    public record AtletaSemVinculoDto(Long atletaId, String nome, String apelido, String clube, String posicao) {

        static AtletaSemVinculoDto de(Atleta atleta) {
            return new AtletaSemVinculoDto(atleta.getId(), atleta.getNome(), atleta.getApelido(),
                    atleta.getClube() == null ? null : atleta.getClube().getAbreviacao(),
                    atleta.getPosicao().getCodigo());
        }
    }

    /** Um atleta do arquivo com o vínculo atual. */
    public record AtletaCartolaDto(Long cartolaId, String apelido, String nome, String clubeAbreviacao,
            String posicao, BigDecimal preco, BigDecimal media, Integer jogos, Long atletaId,
            TipoVinculo vinculo) {

        static AtletaCartolaDto de(AtletaCartola2026 a) {
            return new AtletaCartolaDto(a.getCartolaId(), a.getApelido(), a.getNome(), a.getClubeAbreviacao(),
                    a.getPosicao().getCodigo(), a.getPreco(), a.getMedia(), a.getJogos(),
                    a.getAtleta() == null ? null : a.getAtleta().getId(), a.getVinculo());
        }
    }

    public record VincularAtletaRequest(@NotNull Long atletaId) {
    }

    public record VincularClubeRequest(@NotNull Long clubeId) {
    }
}
