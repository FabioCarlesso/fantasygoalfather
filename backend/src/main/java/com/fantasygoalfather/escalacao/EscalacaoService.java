package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Esquema;
import com.fantasygoalfather.catalogo.EsquemaRepository;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.escalacao.ConsultasEscalacao.AtletaBase;
import com.fantasygoalfather.escalacao.CreditoDtos.CreditoRodadaDto;
import com.fantasygoalfather.escalacao.EscalacaoDtos.AtletaEscaladoDto;
import com.fantasygoalfather.escalacao.EscalacaoDtos.ErroEscalacao;
import com.fantasygoalfather.escalacao.EscalacaoDtos.EscalacaoDto;
import com.fantasygoalfather.escalacao.EscalacaoDtos.ReservaDto;
import com.fantasygoalfather.escalacao.EscalacaoDtos.SalvarEscalacaoRequest;
import com.fantasygoalfather.escalacao.EscalacaoDtos.TimeResumoDto;
import com.fantasygoalfather.escalacao.ValidadorEscalacao.Candidato;
import com.fantasygoalfather.escalacao.ValidadorEscalacao.Pedido;
import com.fantasygoalfather.escalacao.ValidadorEscalacao.Resultado;
import com.fantasygoalfather.mercado.MercadoService;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Escalação da rodada: salvar a do usuário (com todas as validações e a trava do mercado) e consultar a própria
 * ou a de outro time (essa só com o mercado da rodada fechado).
 */
@Service
@Transactional(readOnly = true)
public class EscalacaoService {

    private final TimeRepository times;
    private final EscalacaoRepository escalacoes;
    private final EsquemaRepository esquemas;
    private final RodadaRepository rodadas;
    private final CatalogoService catalogo;
    private final MercadoService mercado;
    private final TimeService timeService;
    private final ConsultasEscalacao consultas;
    private final CreditoPatrimonioService creditos;
    private final Clock relogio;

    public EscalacaoService(TimeRepository times, EscalacaoRepository escalacoes, EsquemaRepository esquemas,
            RodadaRepository rodadas, CatalogoService catalogo, MercadoService mercado, TimeService timeService,
            ConsultasEscalacao consultas, CreditoPatrimonioService creditos, Clock relogio) {
        this.times = times;
        this.escalacoes = escalacoes;
        this.esquemas = esquemas;
        this.rodadas = rodadas;
        this.catalogo = catalogo;
        this.mercado = mercado;
        this.timeService = timeService;
        this.consultas = consultas;
        this.creditos = creditos;
        this.relogio = relogio;
    }

    /** Escalação do usuário na rodada atual (vazia se ele ainda não escalou). */
    public EscalacaoDto minha(Long usuarioId) {
        Time time = times.findByUsuarioId(usuarioId).orElseThrow(EscalacaoException::semTime);
        Rodada rodada = mercado.rodadaAtual(catalogo.temporada(null));
        return dto(time, rodada);
    }

    /**
     * Salva a escalação do usuário na rodada atual. Mercado fechado: 423. Regras violadas: 422 com todos os
     * erros. O preço de compra de cada atleta é o do mercado da rodada.
     */
    @Transactional
    public EscalacaoDto salvar(Long usuarioId, SalvarEscalacaoRequest request) {
        Time time = times.travarPorUsuario(usuarioId).orElseThrow(EscalacaoException::semTime);
        Temporada temporada = catalogo.temporada(null);
        Rodada rodada = mercado.rodadaAtual(temporada);
        if (!mercado.mercadoAberto(rodada)) {
            throw EscalacaoException.mercadoFechado(rodada.getNumero());
        }

        String codigoEsquema = request.esquema().strip();
        Esquema esquema = esquemas.findAll().stream()
                .filter(e -> e.getCodigo().equals(codigoEsquema))
                .findFirst().orElse(null);
        Set<Long> ids = new LinkedHashSet<>(request.atletas());
        ids.addAll(request.reservasOuVazio());
        if (request.reservaLuxo() != null) {
            ids.add(request.reservaLuxo());
        }
        if (request.capitao() != null) {
            ids.add(request.capitao());
        }
        Map<Long, BigDecimal> precos = mercado.precos(rodada, ids);
        Map<Long, Candidato> candidatos = new HashMap<>();
        for (AtletaBase a : consultas.atletas(ids).values()) {
            candidatos.put(a.id(), new Candidato(a.id(), a.apelido(), a.posicao(), a.temClube(), a.status(),
                    precos.get(a.id())));
        }
        Resultado resultado = ValidadorEscalacao.validar(
                new Pedido(codigoEsquema, esquema == null ? null : esquema.vagas(), request.atletas(),
                        request.capitao(), request.reservasOuVazio(), request.reservaLuxo()),
                candidatos, timeService.patrimonioAntes(time, rodada),
                timeService.config(temporada).isBloquearIndisponivel(), timeService.config(temporada).isReservas(),
                timeService.config(temporada).isReservaLuxo());
        if (!resultado.valido()) {
            throw EscalacaoException.invalida(resultado.erros());
        }

        List<EscalacaoAtleta> atletas = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(request.atletas())) {
            atletas.add(new EscalacaoAtleta(id, precos.get(id)));
        }
        Escalacao escalacao = escalacoes.findByTimeIdAndRodadaId(time.getId(), rodada.getId())
                .orElseGet(() -> new Escalacao(time, rodada));
        escalacao.definir(esquema, request.capitao(), atletas, request.reservasOuVazio(), request.reservaLuxo(), false,
                OffsetDateTime.now(relogio));
        escalacoes.saveAndFlush(escalacao);
        return dto(time, rodada);
    }

    /**
     * Escalação de um time numa rodada da temporada. A do próprio usuário sempre aparece; a dos outros, só
     * depois do fechamento do mercado da rodada (403 antes).
     */
    public EscalacaoDto daRodada(Long usuarioId, Long timeId, int numero, Integer ano) {
        Time time = times.findById(timeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Time " + timeId + " não encontrado"));
        Temporada temporada = catalogo.temporada(ano);
        Rodada rodada = rodadas.findByTemporadaAndNumero(temporada, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Rodada " + numero + " de " + temporada.getAno() + " não encontrada"));
        if (!time.getUsuarioId().equals(usuarioId) && mercado.mercadoAberto(rodada)) {
            throw EscalacaoException.oculta(numero);
        }
        return dto(time, rodada);
    }

    private EscalacaoDto dto(Time time, Rodada rodada) {
        boolean aberto = mercado.mercadoAberto(rodada);
        BigDecimal patrimonio = timeService.patrimonioAntes(time, rodada);
        BigDecimal pontos = consultas.pontos(time.getId(), rodada.getId()).orElse(null);
        List<CreditoRodadaDto> creditosDaRodada = creditos.daRodada(rodada);
        Escalacao escalacao = escalacoes.findByTimeIdAndRodadaId(time.getId(), rodada.getId()).orElse(null);
        if (escalacao == null) {
            return new EscalacaoDto(rodada.getTemporada().getAno(), rodada.getNumero(), rodada.getStatus(), aberto,
                    TimeResumoDto.de(time), null, null, false, null, patrimonio, BigDecimal.ZERO, patrimonio,
                    pontos, List.of(), List.of(), List.of(), creditosDaRodada);
        }
        List<AtletaEscaladoDto> atletas = consultas.atletasEscalados(escalacao.getId(), rodada.getId(),
                escalacao.getCapitaoId());
        BigDecimal custo = atletas.stream().map(AtletaEscaladoDto::precoCompra).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        List<ReservaDto> reservas = consultas.reservas(escalacao.getId(), rodada.getId());
        List<ErroEscalacao> avisos = new ArrayList<>();
        atletas.stream().filter(a -> ValidadorEscalacao.indisponivel(a.status()))
                .forEach(a -> avisos.add(ValidadorEscalacao.avisoIndisponivel(a.id(), a.apelido(), a.posicao(),
                        a.status())));
        reservas.stream().filter(r -> ValidadorEscalacao.indisponivel(r.status()))
                .forEach(r -> avisos.add(ValidadorEscalacao.avisoIndisponivel(r.id(), r.apelido(), r.posicao(),
                        r.status())));
        return new EscalacaoDto(rodada.getTemporada().getAno(), rodada.getNumero(), rodada.getStatus(), aberto,
                TimeResumoDto.de(time), escalacao.getEsquema().getCodigo(), escalacao.getCapitaoId(),
                escalacao.isCopiada(), escalacao.getAtualizadaEm(), patrimonio, custo, patrimonio.subtract(custo),
                pontos, atletas, List.copyOf(avisos), reservas, creditosDaRodada);
    }
}
