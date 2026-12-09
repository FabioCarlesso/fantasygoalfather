package com.fantasygoalfather.catalogo;

import com.fantasygoalfather.catalogo.CatalogoDtos.AtletaDto;
import com.fantasygoalfather.catalogo.CatalogoDtos.ClubeDto;
import com.fantasygoalfather.catalogo.CatalogoDtos.PartidaDto;
import com.fantasygoalfather.catalogo.CatalogoDtos.RodadaDto;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas do catálogo do campeonato. */
@Service
@Transactional(readOnly = true)
public class CatalogoService {

    private final TemporadaRepository temporadas;
    private final RodadaRepository rodadas;
    private final ClubeRepository clubes;
    private final AtletaRepository atletas;
    private final PartidaRepository partidas;

    public CatalogoService(TemporadaRepository temporadas, RodadaRepository rodadas, ClubeRepository clubes,
            AtletaRepository atletas, PartidaRepository partidas) {
        this.temporadas = temporadas;
        this.rodadas = rodadas;
        this.clubes = clubes;
        this.atletas = atletas;
        this.partidas = partidas;
    }

    /** Temporada pelo ano, ou a temporada atual quando {@code ano} é nulo. */
    public Temporada temporada(Integer ano) {
        if (ano == null) {
            return temporadas.findByAtualTrue()
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Nenhuma temporada marcada como atual"));
        }
        return temporadas.findByAno(ano)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Temporada " + ano + " não encontrada"));
    }

    public Page<RodadaDto> listarRodadas(Integer ano, Pageable pageable) {
        return rodadas.findByTemporada(temporada(ano), pageable).map(RodadaDto::de);
    }

    /**
     * Rodada atual: a primeira ainda não consolidada. Com todas consolidadas (fim de temporada), a última.
     */
    public RodadaDto rodadaAtual(Integer ano) {
        Temporada temporada = temporada(ano);
        return rodadas.findFirstByTemporadaAndStatusNotOrderByNumeroAsc(temporada, StatusRodada.CONSOLIDADA)
                .or(() -> rodadas.findFirstByTemporadaOrderByNumeroDesc(temporada))
                .map(RodadaDto::de)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Temporada " + temporada.getAno() + " ainda não tem rodadas"));
    }

    public Page<PartidaDto> partidasDaRodada(Integer ano, int numero, Pageable pageable) {
        Temporada temporada = temporada(ano);
        Rodada rodada = rodadas.findByTemporadaAndNumero(temporada, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Rodada " + numero + " de " + temporada.getAno() + " não encontrada"));
        return partidas.findByRodada(rodada, pageable).map(PartidaDto::de);
    }

    public Page<ClubeDto> listarClubes(Pageable pageable) {
        return clubes.findAll(pageable).map(ClubeDto::de);
    }

    /** Atletas filtrados por clube, código de posição e status. Filtros nulos são ignorados. */
    public Page<AtletaDto> listarAtletas(Long clubeId, String posicao, StatusAtleta status, Pageable pageable) {
        List<Specification<Atleta>> filtros = new ArrayList<>();
        if (clubeId != null) {
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("clube").get("id"), clubeId));
        }
        if (posicao != null && !posicao.isBlank()) {
            String codigo = posicao.trim().toUpperCase(Locale.ROOT);
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("posicao").get("codigo"), codigo));
        }
        if (status != null) {
            filtros.add((raiz, consulta, cb) -> cb.equal(raiz.get("status"), status));
        }
        return atletas.findAll(Specification.allOf(filtros), pageable).map(AtletaDto::de);
    }
}
