package com.fantasygoalfather.pontuacao;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.regras.RegraScoutRepository;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carrega as regras da temporada do banco e entrega o motor de pontuação pronto. As regras são lidas a cada
 * chamada, então uma edição do ADMIN (peso, posições, multiplicador) vale para o próximo cálculo sem deploy.
 */
@Service
@Transactional(readOnly = true)
public class PontuacaoService {

    private final CatalogoService catalogo;
    private final RegraScoutRepository scouts;
    private final ConfigJogoRepository configs;

    public PontuacaoService(CatalogoService catalogo, RegraScoutRepository scouts, ConfigJogoRepository configs) {
        this.catalogo = catalogo;
        this.scouts = scouts;
        this.configs = configs;
    }

    /** Regras da temporada pelo ano, ou da temporada atual quando {@code ano} é nulo. */
    public RegrasPontuacao regras(Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        ConfigJogo config = configs.findById(temporada.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Temporada " + temporada.getAno() + " sem configuração do jogo"));
        return RegrasPontuacao.de(scouts.findByTemporadaOrderByOrdemAsc(temporada), config);
    }

    /** Motor com as regras atuais da temporada (ano nulo = temporada atual). */
    public CalculadoraPontuacao calculadora(Integer ano) {
        return new CalculadoraPontuacao(regras(ano));
    }
}
