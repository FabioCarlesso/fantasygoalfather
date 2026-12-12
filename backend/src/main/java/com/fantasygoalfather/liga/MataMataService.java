package com.fantasygoalfather.liga;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.RodadaRepository;
import com.fantasygoalfather.catalogo.StatusRodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.catalogo.TemporadaRepository;
import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.liga.CalculadoraMataMata.Confronto;
import com.fantasygoalfather.liga.CalculadoraMataMata.Fase;
import com.fantasygoalfather.liga.CalculadoraMataMata.Lado;
import com.fantasygoalfather.liga.CalculadoraMataMata.Vaga;
import com.fantasygoalfather.liga.CalculadoraRanking.Participante;
import com.fantasygoalfather.liga.ConsultasMataMata.Sorteio;
import com.fantasygoalfather.liga.ConsultasMataMata.VagaSorteada;
import com.fantasygoalfather.liga.LigaDtos.ConfrontoDto;
import com.fantasygoalfather.liga.LigaDtos.FaseDto;
import com.fantasygoalfather.liga.LigaDtos.InscritoDto;
import com.fantasygoalfather.liga.LigaDtos.LadoDto;
import com.fantasygoalfather.liga.LigaDtos.MataMataDto;
import com.fantasygoalfather.liga.LigaDtos.MembroDto;
import com.fantasygoalfather.mercado.MercadoService;
import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Mata-mata (#29): o sorteio da chave e a chave com os resultados. Só o sorteio é gravado; confrontos e vencedores
 * são calculados a cada consulta a partir das rodadas consolidadas ({@link CalculadoraMataMata}), então uma correção
 * reprocessada aparece sozinha.
 */
@Service
@Transactional(readOnly = true)
public class MataMataService {

    private final LigaService ligas;
    private final LigaRepository repositorio;
    private final ConsultasLiga consultas;
    private final ConsultasMataMata mataMata;
    private final CatalogoService catalogo;
    private final TemporadaRepository temporadas;
    private final RodadaRepository rodadas;
    private final ConfigJogoRepository configs;
    private final MercadoService mercado;
    private final Clock relogio;
    private final Random aleatorio = new SecureRandom();

    MataMataService(LigaService ligas, LigaRepository repositorio, ConsultasLiga consultas,
            ConsultasMataMata mataMata, CatalogoService catalogo, TemporadaRepository temporadas,
            RodadaRepository rodadas, ConfigJogoRepository configs, MercadoService mercado, Clock relogio) {
        this.ligas = ligas;
        this.repositorio = repositorio;
        this.consultas = consultas;
        this.mataMata = mataMata;
        this.catalogo = catalogo;
        this.temporadas = temporadas;
        this.rodadas = rodadas;
        this.configs = configs;
        this.mercado = mercado;
        this.relogio = relogio;
    }

    /**
     * A chave: antes do sorteio, os inscritos; depois, as fases com os resultados.
     *
     * @throws RecursoNaoEncontradoException liga que o usuário não vê ou que não é mata-mata
     */
    public MataMataDto chave(Long ligaId, UsuarioLogado eu) {
        Liga liga = ligas.acessivel(ligaId, eu);
        if (liga.getTipo() != TipoLiga.MATA_MATA) {
            throw new RecursoNaoEncontradoException("Esta liga não é um mata-mata");
        }
        Optional<Sorteio> sorteio = mataMata.sorteio(ligaId);
        if (sorteio.isEmpty()) {
            List<InscritoDto> inscritos = consultas.membros(ligaId).stream()
                    .sorted(Comparator.comparing(MembroDto::entrouEm).thenComparing(MembroDto::usuarioId))
                    .map(m -> new InscritoDto(m.usuarioId(), m.nome(), m.time(), eu.id().equals(m.usuarioId())))
                    .toList();
            return new MataMataDto(ligas.dto(liga), null, false, inscritos, List.of(), null);
        }
        Temporada temporada = temporadas.findById(sorteio.get().temporadaId()).orElseThrow();
        int inicial = sorteio.get().rodadaInicial();
        Map<Long, Participante> porUsuario = participantes(ligaId, temporada).stream()
                .collect(Collectors.toMap(Participante::usuarioId, Function.identity()));
        List<Vaga> vagas = mataMata.vagas(ligaId).stream()
                .map(v -> new Vaga(v.posicao(), v.semente(), porUsuario.get(v.usuarioId()))).toList();
        Set<Integer> consolidadas = new HashSet<>(consultas.rodadasConsolidadas(temporada.getId()));
        // Quem escalou só importa (e só aparece) nas rodadas já consolidadas.
        Map<Integer, Set<Long>> escalados = new HashMap<>();
        for (int fase = 0; fase < liga.getConfig().fases(); fase++) {
            int rodada = inicial + fase;
            if (consolidadas.contains(rodada)) {
                escalados.put(rodada, consultas.timesEscalados(temporada.getId(), rodada));
            }
        }
        List<Fase> fases = CalculadoraMataMata.fases(vagas, inicial, liga.getConfig().desempateMataMata(),
                consolidadas, escalados);
        Map<Integer, StatusRodada> status = new HashMap<>();
        for (Fase f : fases) {
            rodadas.findByTemporadaAndNumero(temporada, f.rodada()).ifPresent(r -> status.put(f.rodada(),
                    r.getStatus()));
        }
        Participante campeao = CalculadoraMataMata.campeao(fases);
        return new MataMataDto(ligas.dto(liga), temporada.getAno(), true, List.of(),
                fases.stream().map(f -> new FaseDto(f.numero(), f.rodada(), status.get(f.rodada()),
                        f.confrontos().stream().map(c -> dto(c, eu)).toList())).toList(),
                campeao == null ? null : lado(vagas, campeao, eu));
    }

    /**
     * Sorteia a chave com os membros atuais. Só com o mata-mata completo (membros = vagas), uma única vez e antes de a
     * rodada inicial começar: depois dela, edite a rodada inicial.
     */
    @Transactional
    public MataMataDto sortear(Long ligaId, UsuarioLogado admin) {
        Liga liga = repositorio.travar(ligaId).orElseThrow(() -> new RecursoNaoEncontradoException(
                "Liga não encontrada"));
        if (liga.getTipo() != TipoLiga.MATA_MATA) {
            throw conflito("Só o mata-mata tem sorteio de chave");
        }
        if (mataMata.sorteado(ligaId)) {
            throw conflito("A chave deste mata-mata já foi sorteada");
        }
        ConfigLiga config = liga.getConfig();
        int membros = consultas.contarMembros(ligaId);
        if (membros != config.vagas()) {
            throw conflito("O sorteio precisa das " + config.vagas() + " vagas preenchidas: faltam "
                    + (config.vagas() - membros));
        }
        Temporada temporada = catalogo.temporada(null);
        Optional<Rodada> inicial = rodadas.findByTemporadaAndNumero(temporada, config.rodadaInicial());
        // Fora do calendário, ela já passou se alguma rodada dali em diante foi consolidada.
        boolean comecou = inicial.isPresent() ? !mercado.mercadoAberto(inicial.get())
                : consultas.rodadasConsolidadas(temporada.getId()).stream().anyMatch(n -> n >= config.rodadaInicial());
        if (comecou) {
            throw conflito("O mercado da rodada " + config.rodadaInicial()
                    + " já fechou: escolha uma rodada inicial que ainda não começou");
        }
        List<Participante> participantes = participantes(ligaId, temporada);
        List<Participante> porSemente;
        List<Integer> sementes;
        if (config.chaveamento() == Chaveamento.RANKING) {
            porSemente = CalculadoraMataMata.classificar(participantes, anterior(temporada, config.rodadaInicial()),
                    config.desempateMataMata());
            sementes = CalculadoraMataMata.sementesPorPosicao(config.vagas());
        } else {
            porSemente = new ArrayList<>(participantes);
            Collections.shuffle(porSemente, aleatorio);
            sementes = IntStream.rangeClosed(1, config.vagas()).boxed().toList();
        }
        List<VagaSorteada> vagas = new ArrayList<>();
        for (int posicao = 1; posicao <= sementes.size(); posicao++) {
            int semente = sementes.get(posicao - 1);
            vagas.add(new VagaSorteada(posicao, semente, porSemente.get(semente - 1).usuarioId()));
        }
        mataMata.gravar(ligaId, temporada.getId(), config.rodadaInicial(), OffsetDateTime.now(relogio), admin.id(),
                vagas);
        return chave(ligaId, admin);
    }

    private List<Participante> participantes(Long ligaId, Temporada temporada) {
        BigDecimal iniciais = configs.findById(temporada.getId()).map(ConfigJogo::getCartoletasIniciais)
                .orElse(BigDecimal.ZERO);
        return consultas.participantes(ligaId, temporada.getId(), iniciais);
    }

    /** Última rodada consolidada antes da inicial: a classificação do chaveamento por ranking vai até ela. */
    private Integer anterior(Temporada temporada, int rodadaInicial) {
        return consultas.rodadasConsolidadas(temporada.getId()).stream().filter(n -> n < rodadaInicial)
                .max(Comparator.naturalOrder()).orElse(null);
    }

    private static ConfrontoDto dto(Confronto c, UsuarioLogado eu) {
        return new ConfrontoDto(c.numero(), lado(c.a(), eu), lado(c.b(), eu),
                c.vencedor() == null ? null : c.vencedor().participante().usuarioId(), c.motivo(), c.criterio());
    }

    private static LadoDto lado(Lado lado, UsuarioLogado eu) {
        if (lado == null) {
            return null;
        }
        Participante p = lado.participante();
        return new LadoDto(p.usuarioId(), p.nome(), p.timeId(), p.time(), lado.semente(), lado.pontos(),
                lado.escalou(), eu.id().equals(p.usuarioId()));
    }

    private static LadoDto lado(List<Vaga> vagas, Participante campeao, UsuarioLogado eu) {
        int semente = vagas.stream().filter(v -> v.participante() == campeao).findFirst().orElseThrow().semente();
        return lado(new Lado(campeao, semente, null, false), eu);
    }

    private static ResponseStatusException conflito(String mensagem) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensagem);
    }
}
