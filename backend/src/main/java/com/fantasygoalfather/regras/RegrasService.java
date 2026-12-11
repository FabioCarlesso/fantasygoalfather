package com.fantasygoalfather.regras;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.EsquemaRepository;
import com.fantasygoalfather.catalogo.Posicao;
import com.fantasygoalfather.catalogo.PosicaoRepository;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.regras.RegrasDtos.AtualizarConfigRequest;
import com.fantasygoalfather.regras.RegrasDtos.AtualizarScoutRequest;
import com.fantasygoalfather.regras.RegrasDtos.ConfigDto;
import com.fantasygoalfather.regras.RegrasDtos.EsquemaDto;
import com.fantasygoalfather.regras.RegrasDtos.RegrasDto;
import com.fantasygoalfather.regras.RegrasDtos.ScoutDto;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Regras do jogo por temporada. Lidas do banco a cada consulta, então uma edição do ADMIN vale para os
 * próximos cálculos sem deploy.
 */
@Service
@Transactional(readOnly = true)
public class RegrasService {

    private final CatalogoService catalogo;
    private final RegraScoutRepository scouts;
    private final ConfigJogoRepository configs;
    private final EsquemaRepository esquemas;
    private final PosicaoRepository posicoes;

    public RegrasService(CatalogoService catalogo, RegraScoutRepository scouts, ConfigJogoRepository configs,
            EsquemaRepository esquemas, PosicaoRepository posicoes) {
        this.catalogo = catalogo;
        this.scouts = scouts;
        this.configs = configs;
        this.esquemas = esquemas;
        this.posicoes = posicoes;
    }

    /** Regras da temporada pelo ano, ou da temporada atual quando {@code ano} é nulo. */
    public RegrasDto buscar(Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        return new RegrasDto(
                temporada.getAno(),
                ConfigDto.de(config(temporada)),
                scouts.findByTemporadaOrderByOrdemAsc(temporada).stream().map(ScoutDto::de).toList(),
                esquemas.findAllByOrderByIdAsc().stream().map(EsquemaDto::de).toList());
    }

    @Transactional
    public ConfigDto atualizarConfig(Integer ano, AtualizarConfigRequest req) {
        ConfigJogo config = config(catalogo.temporada(ano));
        config.atualizar(req.multiplicadorCapitao(), req.cartoletasIniciais(), req.minutosMinimosSg(),
                req.minutosFechamentoMercado(), req.partidaForaDaJanela(), req.bloquearIndisponivel());
        if (req.amarelosParaSuspensao() != null) {
            config.definirAmarelosParaSuspensao(req.amarelosParaSuspensao());
        }
        if (req.reservas() != null) {
            config.definirReservas(req.reservas());
        }
        if (req.reservaLuxo() != null) {
            config.definirReservaLuxo(req.reservaLuxo());
        }
        if (req.valorizacao() != null) {
            config.definirValorizacao(req.valorizacao().aplicarA(config.getValorizacao()));
        }
        return ConfigDto.de(config);
    }

    @Transactional
    public ScoutDto atualizarScout(Integer ano, String codigo, AtualizarScoutRequest req) {
        Temporada temporada = catalogo.temporada(ano);
        String codigoNormalizado = codigo.trim().toUpperCase(Locale.ROOT);
        RegraScout regra = scouts.findByTemporadaAndCodigo(temporada, codigoNormalizado)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Scout " + codigoNormalizado + " não encontrado em " + temporada.getAno()));
        regra.atualizar(req.descricao().trim(), req.peso(), validarPosicoes(req.posicoes()));
        return ScoutDto.de(regra);
    }

    private ConfigJogo config(Temporada temporada) {
        return configs.findById(temporada.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Temporada " + temporada.getAno() + " sem configuração do jogo"));
    }

    /** Normaliza para maiúsculas, remove repetidos e rejeita códigos de posição inexistentes. */
    private List<String> validarPosicoes(List<String> informadas) {
        Set<String> validas = posicoes.findAll().stream().map(Posicao::getCodigo).collect(Collectors.toSet());
        List<String> normalizadas = informadas.stream()
                .map(p -> p.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        List<String> invalidas = normalizadas.stream().filter(p -> !validas.contains(p)).toList();
        if (!invalidas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Posições inválidas: " + invalidas);
        }
        return normalizadas;
    }
}
