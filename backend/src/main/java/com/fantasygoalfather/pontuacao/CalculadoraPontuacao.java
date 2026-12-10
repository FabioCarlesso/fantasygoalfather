package com.fantasygoalfather.pontuacao;

import com.fantasygoalfather.pontuacao.RegrasPontuacao.PesoScout;
import com.fantasygoalfather.regras.PartidaForaDaJanela;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Motor de pontuação (docs/REGRAS.md, seção 3). Puro: não conhece banco nem fornecedor de dados; recebe scouts
 * normalizados e as regras da temporada e devolve pontos. Reproduz o Cartola 2026 com os pesos do seed.
 *
 * <ul>
 * <li><b>Atleta:</b> Σ scout × peso, só dos scouts aplicáveis à posição. O SG exige ter entrado em campo e jogado
 * os minutos mínimos. Scouts recebidos sem entrar em campo (cartão no banco) contam, como no Cartola 2026.</li>
 * <li><b>Técnico:</b> Σ pontos de todos os jogadores do clube na partida ÷ 11, arredondado a 2 casas, mais os
 * scouts do próprio técnico (V × peso).</li>
 * <li><b>Time:</b> Σ pontos dos titulares + pontos do capitão × (multiplicador − 1).</li>
 * </ul>
 *
 * Scouts sem regra na temporada são ignorados: só pontua o que está na tabela.
 */
public class CalculadoraPontuacao {

    /** Código da posição de técnico. */
    public static final String TECNICO = "TEC";

    /** Scout de jogo sem sofrer gol, sujeito aos minutos mínimos de {@code config_jogo}. */
    static final String SG = "SG";

    /** A soma dos jogadores do clube é dividida pelo tamanho de um time titular, não pelos que jogaram. */
    private static final BigDecimal JOGADORES_POR_TIME = BigDecimal.valueOf(11);

    /** Pontos são exibidos e comparados com 2 casas decimais. */
    private static final int CASAS = 2;

    private final RegrasPontuacao regras;

    public CalculadoraPontuacao(RegrasPontuacao regras) {
        this.regras = Objects.requireNonNull(regras, "regras");
    }

    public RegrasPontuacao regras() {
        return regras;
    }

    /** Σ scout × peso dos scouts aplicáveis à posição. Para o técnico, só os scouts dele (V). */
    public BigDecimal pontosAtleta(ScoutsAtleta atleta) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> scout : atleta.scouts().entrySet()) {
            PesoScout peso = regras.pesos().get(scout.getKey());
            if (peso == null || !peso.aplicaA(atleta.posicao()) || scout.getValue() == 0) {
                continue;
            }
            if (SG.equals(scout.getKey()) && !ganhaSg(atleta)) {
                continue;
            }
            total = total.add(peso.peso().multiply(BigDecimal.valueOf(scout.getValue())));
        }
        return arredondar(total);
    }

    /**
     * Pontos do técnico: Σ pontos dos jogadores do clube na partida ÷ 11 (2 casas) + scouts do técnico.
     * Entram todos os jogadores do clube que pontuaram, inclusive os que levaram cartão sem entrar em campo.
     * Técnicos na lista de jogadores são ignorados.
     */
    public BigDecimal pontosTecnico(ScoutsAtleta tecnico, Collection<ScoutsAtleta> jogadoresDoClube) {
        BigDecimal soma = jogadoresDoClube.stream()
                .filter(j -> !TECNICO.equals(j.posicao()))
                .map(this::pontosAtleta)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal media = soma.divide(JOGADORES_POR_TIME, CASAS, RoundingMode.HALF_UP);
        return arredondar(media.add(pontosAtleta(tecnico)));
    }

    /**
     * Pontua todos os atletas e técnicos de um clube numa partida.
     *
     * @param atletasDoClube jogadores e técnico(s) do clube que têm scouts na partida
     * @param partidaNaJanela {@code false} se a partida foi adiada ou antecipada para fora da janela da rodada;
     *        com {@link PartidaForaDaJanela#INVALIDA} todos pontuam 0
     * @return pontos por ID do atleta, na ordem recebida
     */
    public Map<Long, BigDecimal> pontuarClube(Collection<ScoutsAtleta> atletasDoClube, boolean partidaNaJanela) {
        Map<Long, BigDecimal> pontos = new LinkedHashMap<>();
        boolean anulada = !partidaNaJanela && regras.partidaForaDaJanela() == PartidaForaDaJanela.INVALIDA;
        List<ScoutsAtleta> jogadores = atletasDoClube.stream().filter(a -> !TECNICO.equals(a.posicao())).toList();
        for (ScoutsAtleta atleta : atletasDoClube) {
            BigDecimal valor;
            if (anulada) {
                valor = arredondar(BigDecimal.ZERO);
            } else if (TECNICO.equals(atleta.posicao())) {
                valor = pontosTecnico(atleta, jogadores);
            } else {
                valor = pontosAtleta(atleta);
            }
            pontos.put(atleta.atletaId(), valor);
        }
        return pontos;
    }

    /**
     * Pontos do time: Σ titulares + capitão × (multiplicador − 1). O capitão que não jogou tem 0 pontos, então
     * não acrescenta nada (não há troca automática).
     *
     * @param pontosDosTitulares pontos de cada titular (11 jogadores + técnico); quem não jogou vale 0
     * @param capitaoId ID do capitão, ou {@code null} se o time não escolheu
     * @throws IllegalArgumentException se o capitão não está entre os titulares
     */
    public BigDecimal pontosTime(Map<Long, BigDecimal> pontosDosTitulares, Long capitaoId) {
        BigDecimal soma = pontosDosTitulares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (capitaoId == null) {
            return arredondar(soma);
        }
        BigDecimal pontosCapitao = pontosDosTitulares.get(capitaoId);
        if (pontosCapitao == null) {
            throw new IllegalArgumentException("Capitão " + capitaoId + " não está entre os titulares");
        }
        BigDecimal bonus = pontosCapitao.multiply(regras.multiplicadorCapitao().subtract(BigDecimal.ONE));
        return arredondar(soma.add(bonus));
    }

    private boolean ganhaSg(ScoutsAtleta atleta) {
        if (!atleta.entrouEmCampo()) {
            return false;
        }
        return atleta.minutosJogados() == null || atleta.minutosJogados() >= regras.minutosMinimosSg();
    }

    private static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(CASAS, RoundingMode.HALF_UP);
    }
}
