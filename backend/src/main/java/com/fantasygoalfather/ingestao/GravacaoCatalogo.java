package com.fantasygoalfather.ingestao;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
import com.fantasygoalfather.catalogo.MapeamentoExterno;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Entidade;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.MapeamentoExternoRepository;
import com.fantasygoalfather.catalogo.Partida;
import com.fantasygoalfather.catalogo.PartidaRepository;
import com.fantasygoalfather.catalogo.Posicao;
import com.fantasygoalfather.catalogo.PosicaoRepository;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.ingestao.ProvedorDados.AtletaExterno;
import com.fantasygoalfather.ingestao.ProvedorDados.ClubeExterno;
import com.fantasygoalfather.ingestao.ProvedorDados.PartidaExterna;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava no catálogo o que veio de um {@link ProvedorDados}, de forma idempotente: cada entidade é achada
 * pelo ID externo em {@code mapeamento_externo}; se já existe, é atualizada, senão é criada e mapeada.
 * <ul>
 *   <li>Partida remarcada: atualiza data, rodada, status e placar. A que tem resultado manual do ADMIN não muda.</li>
 *   <li>Atleta transferido: muda de clube mantendo o mesmo registro (e o histórico ligado a ele).</li>
 *   <li>Atleta que saiu do elenco e não está em outro clube sincronizado: fica sem clube. Um elenco vazio
 *   é tratado como falha do provedor e não tira ninguém do clube.</li>
 *   <li>Nome e posição de quem já existe não são sobrescritos (podem ter sido corrigidos pelo Cartola/ADMIN).</li>
 * </ul>
 */
@Service
public class GravacaoCatalogo {

    private static final Logger log = LoggerFactory.getLogger(GravacaoCatalogo.class);

    private final TemporadaRepository temporadas;
    private final RodadaRepository rodadas;
    private final ClubeRepository clubes;
    private final AtletaRepository atletas;
    private final PartidaRepository partidas;
    private final PosicaoRepository posicoes;
    private final MapeamentoExternoRepository mapeamentos;

    GravacaoCatalogo(TemporadaRepository temporadas, RodadaRepository rodadas, ClubeRepository clubes,
            AtletaRepository atletas, PartidaRepository partidas, PosicaoRepository posicoes,
            MapeamentoExternoRepository mapeamentos) {
        this.temporadas = temporadas;
        this.rodadas = rodadas;
        this.clubes = clubes;
        this.atletas = atletas;
        this.partidas = partidas;
        this.posicoes = posicoes;
        this.mapeamentos = mapeamentos;
    }

    /** Clubes da liga; devolve quantos foram processados. */
    @Transactional
    public int gravarClubes(Provedor provedor, List<ClubeExterno> externos) {
        externos.forEach(c -> garantirClube(provedor, c));
        return externos.size();
    }

    /** Tabela da temporada (cria a temporada e as rodadas que faltam); devolve quantas partidas. */
    @Transactional
    public int gravarPartidas(Provedor provedor, int ano, List<PartidaExterna> externas) {
        Temporada temporada = temporadas.findByAno(ano)
                .orElseGet(() -> temporadas.save(new Temporada(ano, false)));
        Map<Integer, Rodada> porNumero = new HashMap<>();
        for (PartidaExterna externa : externas) {
            Rodada rodada = porNumero.computeIfAbsent(externa.rodada(), n -> rodadas
                    .findByTemporadaAndNumero(temporada, n)
                    .orElseGet(() -> rodadas.save(new Rodada(temporada, n, StatusRodada.ABERTO, null))));
            Clube casa = garantirClube(provedor, externa.casa());
            Clube visitante = garantirClube(provedor, externa.visitante());
            Partida partida = mapeado(Entidade.PARTIDA, provedor, externa.id())
                    .flatMap(partidas::travar)
                    .orElse(null);
            if (partida == null) {
                partida = partidas.save(new Partida(rodada, casa, visitante, externa.dataHora(), externa.status()));
                mapear(Entidade.PARTIDA, partida.getId(), provedor, externa.id());
            }
            if (!partida.isResultadoManual()) {
                partida.atualizar(rodada, externa.dataHora(), externa.status(), externa.placarCasa(),
                        externa.placarVisitante());
            }
        }
        return externas.size();
    }

    /** Elenco atual de um clube; devolve quantos atletas ficaram no clube. */
    @Transactional
    public int gravarElenco(Provedor provedor, ClubeExterno clubeExterno, List<AtletaExterno> elenco) {
        Clube clube = garantirClube(provedor, clubeExterno);
        if (elenco.isEmpty()) {
            // Elenco vazio é falha do provedor (entressafra, dado ainda não publicado), não um clube sem
            // jogadores: não tira ninguém do clube.
            log.warn("Elenco vazio para {} no provedor {}: atletas mantidos no clube", clube.getNome(), provedor);
            return 0;
        }
        Map<String, Posicao> posicoesPorCodigo = new HashMap<>();
        Set<Long> noElenco = new HashSet<>();
        for (AtletaExterno externo : elenco) {
            Atleta atleta = mapeado(Entidade.ATLETA, provedor, externo.id()).flatMap(atletas::findById).orElse(null);
            if (atleta == null) {
                Posicao posicao = externo.posicao() == null ? null
                        : posicoesPorCodigo.computeIfAbsent(externo.posicao(),
                                c -> posicoes.findByCodigo(c).orElse(null));
                if (posicao == null) {
                    log.warn("Atleta {} ({}) ignorado: posição desconhecida", externo.id(), externo.nome());
                    continue;
                }
                String nome = limitar(externo.nome(), 150);
                atleta = new Atleta(nome, limitar(externo.nome(), 100), posicao, clube, StatusAtleta.PROVAVEL);
                atleta.definirFoto(limitar(externo.fotoUrl(), 500));
                atleta = atletas.save(atleta);
                mapear(Entidade.ATLETA, atleta.getId(), provedor, externo.id());
            } else {
                if (atleta.getClube() == null || !atleta.getClube().getId().equals(clube.getId())) {
                    log.info("Atleta {} transferido para {}", atleta.getApelido(), clube.getNome());
                    atleta.transferirPara(clube);
                }
                if (atleta.getFotoUrl() == null && externo.fotoUrl() != null) {
                    atleta.definirFoto(limitar(externo.fotoUrl(), 500));
                }
            }
            noElenco.add(atleta.getId());
        }
        // Quem o provedor tinha neste clube e não está mais no elenco fica sem clube (até aparecer em outro).
        List<Atleta> doClube = atletas.findAll(doClube(clube));
        for (Atleta atleta : doClube) {
            if (!noElenco.contains(atleta.getId())
                    && mapeamentos.findByEntidadeAndProvedorAndIdInterno(Entidade.ATLETA, provedor, atleta.getId())
                            .isPresent()) {
                log.info("Atleta {} saiu do elenco de {}", atleta.getApelido(), clube.getNome());
                atleta.transferirPara(null);
            }
        }
        return noElenco.size();
    }

    /**
     * Garante no catálogo os atletas que aparecem numa partida (ex.: estatísticas de {@code fixtures/players}),
     * sem mexer nos que já existem: nem clube, nem nome, nem posição (a partida pode ser antiga e o atleta já
     * ter se transferido). Os novos são criados no clube {@code idClubeExterno} (se mapeado), com a posição
     * provisória informada, e mapeados como em {@link #gravarElenco}.
     *
     * @return id interno por id externo; quem não pôde ser criado (posição desconhecida) fica de fora
     */
    @Transactional
    public Map<String, Long> garantirAtletas(Provedor provedor, String idClubeExterno, List<AtletaExterno> externos) {
        Clube clube = idClubeExterno == null ? null
                : mapeado(Entidade.CLUBE, provedor, idClubeExterno).flatMap(clubes::findById).orElse(null);
        Map<String, Posicao> posicoesPorCodigo = new HashMap<>();
        Map<String, Long> ids = new HashMap<>();
        for (AtletaExterno externo : externos) {
            Optional<Long> existente = mapeado(Entidade.ATLETA, provedor, externo.id())
                    .filter(atletas::existsById);
            if (existente.isPresent()) {
                ids.put(externo.id(), existente.get());
                continue;
            }
            Posicao posicao = externo.posicao() == null ? null
                    : posicoesPorCodigo.computeIfAbsent(externo.posicao(), c -> posicoes.findByCodigo(c).orElse(null));
            if (posicao == null) {
                log.warn("Atleta {} ({}) não criado: posição desconhecida", externo.id(), externo.nome());
                continue;
            }
            String nome = externo.nome() == null || externo.nome().isBlank()
                    ? "Atleta " + externo.id() : externo.nome();
            Atleta atleta = new Atleta(limitar(nome, 150), limitar(nome, 100), posicao, clube, StatusAtleta.PROVAVEL);
            atleta.definirFoto(limitar(externo.fotoUrl(), 500));
            atleta = atletas.save(atleta);
            mapear(Entidade.ATLETA, atleta.getId(), provedor, externo.id());
            log.info("Atleta {} ({}) criado a partir das estatísticas da partida", nome, externo.id());
            ids.put(externo.id(), atleta.getId());
        }
        return ids;
    }

    private Clube garantirClube(Provedor provedor, ClubeExterno externo) {
        return mapeado(Entidade.CLUBE, provedor, externo.id())
                .flatMap(clubes::findById)
                .orElseGet(() -> {
                    Clube novo = clubes.save(new Clube(limitar(externo.nome(), 100), externo.abreviacao(),
                            limitar(externo.escudoUrl(), 500)));
                    mapear(Entidade.CLUBE, novo.getId(), provedor, externo.id());
                    return novo;
                });
    }

    private Optional<Long> mapeado(Entidade entidade, Provedor provedor, String idExterno) {
        return mapeamentos.findByEntidadeAndProvedorAndIdExterno(entidade, provedor, idExterno)
                .map(MapeamentoExterno::getIdInterno);
    }

    private void mapear(Entidade entidade, Long idInterno, Provedor provedor, String idExterno) {
        // Mapeamento órfão (entidade apagada): substitui pelo novo.
        mapeamentos.findByEntidadeAndProvedorAndIdExterno(entidade, provedor, idExterno).ifPresent(m -> {
            mapeamentos.delete(m);
            mapeamentos.flush();
        });
        mapeamentos.save(new MapeamentoExterno(entidade, idInterno, provedor, idExterno));
    }

    private static Specification<Atleta> doClube(Clube clube) {
        return (raiz, consulta, cb) -> cb.equal(raiz.get("clube"), clube);
    }

    private static String limitar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }
}
