package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.StatusPartida;
import com.fantasygoalfather.ingestao.scouts.IngestaoScoutsService;
import com.fantasygoalfather.ingestao.scouts.ScoutsNaPartida;
import com.fantasygoalfather.ingestao.scouts.ScoutsRepositorio;
import com.fantasygoalfather.rodada.CicloRepositorio.ClubeInfo;
import com.fantasygoalfather.rodada.CicloRepositorio.JogadorInfo;
import com.fantasygoalfather.rodada.CicloRepositorio.PartidaCiclo;
import com.fantasygoalfather.rodada.CicloRepositorio.RodadaInfo;
import com.fantasygoalfather.rodada.PartidaAdminDtos.AtletaPartidaDto;
import com.fantasygoalfather.rodada.PartidaAdminDtos.ClubePartidaDto;
import com.fantasygoalfather.rodada.PartidaAdminDtos.PartidaAdminDto;
import com.fantasygoalfather.rodada.PartidaAdminDtos.ResultadoRequest;
import com.fantasygoalfather.rodada.PartidaAdminDtos.ScoutsAtletaRequest;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Plano B da rodada (#22): resultado e scouts de uma partida lançados pelo ADMIN, sem depender da API-Football.
 * Nada aqui recalcula pontos: a próxima apuração (job ou {@link CicloRodadaService#reprocessar}) usa os dados novos.
 */
@Service
class PartidaAdminService {

    private static final Logger log = LoggerFactory.getLogger(PartidaAdminService.class);

    private final CicloRepositorio repositorio;
    private final ApuracaoService apuracao;
    private final CicloRodadaService ciclo;
    private final ScoutsRepositorio scouts;
    private final IngestaoScoutsService ingestao;
    private final TransactionTemplate transacao;

    PartidaAdminService(CicloRepositorio repositorio, ApuracaoService apuracao, CicloRodadaService ciclo,
            ScoutsRepositorio scouts, IngestaoScoutsService ingestao, PlatformTransactionManager transacoes) {
        this.repositorio = repositorio;
        this.apuracao = apuracao;
        this.ciclo = ciclo;
        this.scouts = scouts;
        this.ingestao = ingestao;
        this.transacao = new TransactionTemplate(transacoes);
    }

    PartidaAdminDto detalhe(long partidaId) {
        RodadaInfo rodada = rodada(partidaId);
        PartidaCiclo p = partida(rodada, partidaId);
        Map<Long, ClubeInfo> clubes = repositorio.clubes(List.of(p.clubeCasaId(), p.clubeVisitanteId()));
        return new PartidaAdminDto(p.id(), rodada.ano(), rodada.numero(), rodada.status(), p.dataHora(), p.status(),
                ClubePartidaDto.de(clubes.get(p.clubeCasaId())), ClubePartidaDto.de(clubes.get(p.clubeVisitanteId())),
                p.placarCasa(), p.placarVisitante(), apuracao.prontidao(p, apuracao.janela(rodada)).name(),
                p.mapeada(), p.resultadoManual(), p.scoutsManuais(), atletas(p));
    }

    /** Define status e placar (e a data, se informada) pelo ADMIN. */
    PartidaAdminDto definirResultado(long partidaId, ResultadoRequest req) {
        ciclo.exigirPartidaEditavel(partidaId);
        Integer casa = req.placarCasa();
        Integer visitante = req.placarVisitante();
        if ((casa == null) != (visitante == null)) {
            throw invalido("Informe o placar dos dois times");
        }
        if (req.status() == StatusPartida.ENCERRADA && casa == null) {
            throw invalido("Informe o placar da partida encerrada");
        }
        boolean comPlacar = req.status() == StatusPartida.ENCERRADA || req.status() == StatusPartida.EM_ANDAMENTO;
        repositorio.definirResultadoManual(partidaId, req.status(), comPlacar ? casa : null,
                comPlacar ? visitante : null, req.dataHora());
        log.info("Partida {}: resultado definido pelo ADMIN ({})", partidaId, req);
        return detalhe(partidaId);
    }

    /** Devolve status, placar e data à sincronização: valem os atuais até a próxima. */
    PartidaAdminDto devolverResultado(long partidaId) {
        ciclo.exigirPartidaEditavel(partidaId);
        repositorio.devolverResultado(partidaId);
        log.info("Partida {}: resultado devolvido ao automático", partidaId);
        return detalhe(partidaId);
    }

    /** Dá a partida como pronta só com os scouts gravados, sem esperar a API. */
    PartidaAdminDto darComoPronta(long partidaId) {
        ciclo.exigirPartidaEditavel(partidaId);
        if (partida(rodada(partidaId), partidaId).participacoes() == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lance os scouts da partida antes de dá-la como pronta");
        }
        repositorio.definirScoutsManuais(partidaId, true);
        log.info("Partida {}: pronta só com scouts manuais, definido pelo ADMIN", partidaId);
        return detalhe(partidaId);
    }

    /** Volta a esperar (e buscar) os scouts da API; as correções manuais continuam prevalecendo. */
    PartidaAdminDto voltarAUsarApi(long partidaId) {
        ciclo.exigirPartidaEditavel(partidaId);
        repositorio.definirScoutsManuais(partidaId, false);
        log.info("Partida {}: scouts devolvidos ao automático", partidaId);
        return detalhe(partidaId);
    }

    /** Grava as linhas da grade de uma vez: ou todas, ou nenhuma. */
    PartidaAdminDto lancarScouts(long partidaId, List<ScoutsAtletaRequest> linhas) {
        ciclo.exigirPartidaEditavel(partidaId);
        PartidaCiclo p = partida(rodada(partidaId), partidaId);
        Set<Long> daPartida = new java.util.HashSet<>();
        atletas(p).stream().filter(a -> !"TEC".equals(a.posicao())).forEach(a -> daPartida.add(a.id()));
        transacao.executeWithoutResult(t -> linhas.forEach(linha -> {
            if (!daPartida.contains(linha.atletaId())) {
                throw invalido("O atleta " + linha.atletaId() + " não é jogador de nenhum dos times da partida");
            }
            ingestao.corrigirManual(partidaId, linha.atletaId(), linha.scouts(), linha.entrouEmCampo(),
                    linha.minutos());
        }));
        return detalhe(partidaId);
    }

    private List<AtletaPartidaDto> atletas(PartidaCiclo p) {
        Map<Long, AtletaPartidaDto> linhas = new LinkedHashMap<>();
        for (JogadorInfo j : repositorio.jogadores(List.of(p.clubeCasaId(), p.clubeVisitanteId()))) {
            linhas.put(j.id(), new AtletaPartidaDto(j.id(), j.apelido(), j.posicao(), j.clubeId(), null, null, Map.of(),
                    Set.of(), false));
        }
        // Quem participou entra mesmo que tenha mudado de clube depois, pelo clube da partida.
        for (ScoutsNaPartida s : scouts.daPartida(p.id())) {
            linhas.put(s.atletaId(), new AtletaPartidaDto(s.atletaId(), s.apelido(), s.posicao(), s.clubeId(),
                    s.entrouEmCampo(), s.minutos(), s.scouts(), s.manuais(), s.participacaoManual()));
        }
        return List.copyOf(linhas.values());
    }

    private RodadaInfo rodada(long partidaId) {
        return repositorio.rodadaDaPartida(partidaId).orElseThrow(
                () -> new RecursoNaoEncontradoException("Partida " + partidaId + " não encontrada"));
    }

    private PartidaCiclo partida(RodadaInfo rodada, long partidaId) {
        return repositorio.partidas(rodada.id()).stream().filter(p -> p.id() == partidaId).findFirst().orElseThrow(
                () -> new RecursoNaoEncontradoException("Partida " + partidaId + " não encontrada"));
    }

    private static ResponseStatusException invalido(String mensagem) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
    }
}
