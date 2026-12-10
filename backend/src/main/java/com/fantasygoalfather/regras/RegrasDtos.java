package com.fantasygoalfather.regras;

import com.fantasygoalfather.catalogo.Esquema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Representações das regras expostas pela API e corpos das edições do ADMIN. */
public final class RegrasDtos {

    private RegrasDtos() {
    }

    /** Tudo que o front precisa para validar a escalação e montar a legenda de scouts. */
    public record RegrasDto(Integer temporada, ConfigDto config, List<ScoutDto> scouts, List<EsquemaDto> esquemas) {
    }

    public record ConfigDto(BigDecimal multiplicadorCapitao, BigDecimal cartoletasIniciais, Integer minutosMinimosSg,
            Integer minutosFechamentoMercado, PartidaForaDaJanela partidaForaDaJanela,
            boolean bloquearIndisponivel, Integer amarelosParaSuspensao) {

        static ConfigDto de(ConfigJogo config) {
            return new ConfigDto(config.getMultiplicadorCapitao(), config.getCartoletasIniciais(),
                    config.getMinutosMinimosSg(), config.getMinutosFechamentoMercado(),
                    config.getPartidaForaDaJanela(), config.isBloquearIndisponivel(),
                    config.getAmarelosParaSuspensao());
        }
    }

    public record ScoutDto(String codigo, String descricao, BigDecimal peso, List<String> posicoes) {

        static ScoutDto de(RegraScout regra) {
            return new ScoutDto(regra.getCodigo(), regra.getDescricao(), regra.getPeso(),
                    regra.getPosicoesAplicaveis());
        }
    }

    /** {@code vagas}: número de atletas por código de posição (GOL, LAT, ZAG, MEI, ATA, TEC). */
    public record EsquemaDto(String codigo, Map<String, Integer> vagas) {

        static EsquemaDto de(Esquema esquema) {
            return new EsquemaDto(esquema.getCodigo(), esquema.vagas());
        }
    }

    public record AtualizarConfigRequest(
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 2, fraction = 2) BigDecimal multiplicadorCapitao,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 6, fraction = 2) BigDecimal cartoletasIniciais,
            @NotNull @Min(0) @Max(120) Integer minutosMinimosSg,
            @NotNull @Min(0) @Max(1440) Integer minutosFechamentoMercado,
            @NotNull PartidaForaDaJanela partidaForaDaJanela,
            @NotNull Boolean bloquearIndisponivel,
            // Opcional: omitido mantém o valor atual.
            @Min(1) @Max(10) Integer amarelosParaSuspensao) {
    }

    public record AtualizarScoutRequest(
            @NotBlank @Size(max = 100) String descricao,
            @NotNull @Digits(integer = 4, fraction = 2) BigDecimal peso,
            @NotEmpty List<@NotBlank String> posicoes) {
    }
}
