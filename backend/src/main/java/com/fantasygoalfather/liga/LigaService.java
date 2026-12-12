package com.fantasygoalfather.liga;

import com.fantasygoalfather.conta.LoginLocalService;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fantasygoalfather.liga.LigaDtos.ConviteDto;
import com.fantasygoalfather.liga.LigaDtos.LigaAdminDto;
import com.fantasygoalfather.liga.LigaDtos.LigaDto;
import com.fantasygoalfather.liga.LigaDtos.MembroDto;
import com.fantasygoalfather.liga.LigaDtos.OpcoesMataMataDto;
import com.fantasygoalfather.liga.LigaDtos.SalvarLigaRequest;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Ligas e seus membros: gestão pelo ADMIN e a entrada pelo link de convite.
 * <p>
 * O link é de uso compartilhado (o mesmo para o grupo inteiro), há no máximo um por liga e o ADMIN o revoga ou
 * troca quando quiser. Como no link de ativação, só o SHA-256 do token fica no banco.
 * <p>
 * No mata-mata (#29) as vagas são de quem aceitar o convite primeiro: com a liga cheia ninguém mais entra, e depois
 * do sorteio da chave os membros e as opções ficam travados (só o nome muda).
 */
@Service
@Transactional(readOnly = true)
public class LigaService {

    /** Tamanhos de chave aceitos no mata-mata. */
    static final Set<Integer> VAGAS = Set.of(4, 8, 16, 32);
    /** Rodadas de uma temporada do Brasileirão: a final do mata-mata tem de caber nelas. */
    static final int RODADAS_TEMPORADA = 38;

    private final LigaRepository ligas;
    private final ConsultasLiga consultas;
    private final ConsultasMataMata mataMata;
    private final UsuarioRepository usuarios;
    private final Clock relogio;

    LigaService(LigaRepository ligas, ConsultasLiga consultas, ConsultasMataMata mataMata, UsuarioRepository usuarios,
            Clock relogio) {
        this.ligas = ligas;
        this.consultas = consultas;
        this.mataMata = mataMata;
        this.usuarios = usuarios;
        this.relogio = relogio;
    }

    // ---------------------------------------------------------------- participante

    /** Ligas do usuário, da mais antiga (a principal) para a mais nova. */
    public List<LigaDto> minhas(Long usuarioId) {
        return ligas.doUsuario(usuarioId).stream().map(this::dto).toList();
    }

    /** Liga que o usuário pode ver: é membro dela ou ADMIN. Senão, 404. */
    public Liga acessivel(Long ligaId, UsuarioLogado eu) {
        Liga liga = buscar(ligaId);
        if (eu.papel() != Papel.ADMIN && !consultas.ehMembro(ligaId, eu.id())) {
            throw naoEncontrada();
        }
        return liga;
    }

    public ConviteDto convite(String token, Long usuarioId) {
        Liga liga = doConvite(token);
        return new ConviteDto(liga.getId(), liga.getNome(), liga.getTipo(), consultas.contarMembros(liga.getId()),
                liga.getConfig().vagas(), consultas.ehMembro(liga.getId(), usuarioId));
    }

    /** Entra na liga pelo link de convite (idempotente para quem já é membro). Mata-mata cheio: 409. */
    @Transactional
    public LigaDto entrar(String token, Long usuarioId) {
        Liga liga = travar(doConvite(token).getId());
        incluir(liga, usuarioId);
        return dto(liga);
    }

    // ---------------------------------------------------------------- ADMIN

    public List<LigaAdminDto> listar() {
        return ligas.findAllByOrderByIdAsc().stream().map(this::adminDto).toList();
    }

    /**
     * Cria a liga. Na de pontos corridos quem cria já entra como membro; no mata-mata não, porque cada vaga é de quem
     * aceitar o convite (o ADMIN entra pelo link, se quiser jogar).
     */
    @Transactional
    public LigaAdminDto criar(SalvarLigaRequest request, Long adminId) {
        TipoLiga tipo = request.tipo() == null ? TipoLiga.PONTOS_CORRIDOS : request.tipo();
        ConfigLiga config = tipo == TipoLiga.MATA_MATA ? configMataMata(request, 0)
                : new ConfigLiga(request.desempate(), request.premiacaoMensal());
        Liga liga = ligas.saveAndFlush(new Liga(request.nome().strip(), tipo, config, adminId, agora()));
        if (tipo == TipoLiga.PONTOS_CORRIDOS) {
            consultas.incluir(liga.getId(), adminId, agora());
        }
        return adminDto(liga);
    }

    /**
     * Edita o nome e, se informados, o desempate e a premiação mensal (nulos mantêm os atuais). No mata-mata, também as opções dele, até o
     * sorteio; depois, mudar qualquer opção dá 409.
     */
    @Transactional
    public LigaAdminDto editar(Long id, SalvarLigaRequest request) {
        Liga liga = travar(id);
        ConfigLiga config;
        if (liga.getTipo() == TipoLiga.MATA_MATA) {
            config = configMataMata(request, consultas.contarMembros(id));
            if (!config.equals(liga.getConfig()) && mataMata.sorteado(id)) {
                throw conflito("A chave já foi sorteada: só dá para mudar o nome do mata-mata");
            }
        } else {
            ConfigLiga atual = liga.getConfig();
            config = new ConfigLiga(Objects.requireNonNullElse(request.desempate(), atual.desempate()),
                    Objects.requireNonNullElse(request.premiacaoMensal(), atual.mensal()));
        }
        liga.editar(request.nome().strip(), config);
        return adminDto(liga);
    }

    /**
     * Gera um novo link de convite; o anterior deixa de valer.
     *
     * @return o token em claro (só existe nesta resposta)
     */
    @Transactional
    public String gerarConvite(Long id) {
        String token = LoginLocalService.novoToken();
        buscar(id).gerarConvite(LoginLocalService.hash(token), agora());
        return token;
    }

    @Transactional
    public void revogarConvite(Long id) {
        buscar(id).revogarConvite();
    }

    public List<MembroDto> membros(Long id) {
        buscar(id);
        return consultas.membros(id);
    }

    @Transactional
    public List<MembroDto> adicionar(Long id, Long usuarioId) {
        Liga liga = travar(id);
        if (!usuarios.existsById(usuarioId)) {
            throw new RecursoNaoEncontradoException("Participante " + usuarioId + " não encontrado");
        }
        incluir(liga, usuarioId);
        return consultas.membros(id);
    }

    @Transactional
    public void remover(Long id, Long usuarioId) {
        Liga liga = travar(id);
        if (liga.getTipo() == TipoLiga.MATA_MATA && mataMata.sorteado(id) && consultas.ehMembro(id, usuarioId)) {
            throw conflito("A chave já foi sorteada: ninguém sai do mata-mata");
        }
        consultas.remover(id, usuarioId);
    }

    // ---------------------------------------------------------------- apoio

    LigaDto dto(Liga liga) {
        return new LigaDto(liga.getId(), liga.getNome(), liga.getTipo(), liga.getConfig().desempate(),
                consultas.contarMembros(liga.getId()), opcoes(liga), liga.getConfig().mensal());
    }

    private LigaAdminDto adminDto(Liga liga) {
        return new LigaAdminDto(liga.getId(), liga.getNome(), liga.getTipo(), liga.getConfig().desempate(),
                consultas.contarMembros(liga.getId()), opcoes(liga), liga.getConfig().mensal(),
                liga.getConviteCriadoEm() != null,
                liga.getConviteCriadoEm());
    }

    private OpcoesMataMataDto opcoes(Liga liga) {
        ConfigLiga c = liga.getConfig();
        return liga.getTipo() != TipoLiga.MATA_MATA ? null
                : new OpcoesMataMataDto(c.vagas(), c.rodadaInicial(), c.chaveamento(), c.desempateMataMata(),
                        mataMata.sorteado(liga.getId()));
    }

    /** Inclui o membro; no mata-mata, só se ainda há vaga e a chave não foi sorteada. Já membro: nada muda. */
    private void incluir(Liga liga, Long usuarioId) {
        if (liga.getTipo() == TipoLiga.MATA_MATA && !consultas.ehMembro(liga.getId(), usuarioId)) {
            if (mataMata.sorteado(liga.getId())) {
                throw conflito("A chave do mata-mata já foi sorteada: não entra mais ninguém");
            }
            if (consultas.contarMembros(liga.getId()) >= liga.getConfig().vagas()) {
                throw conflito("O mata-mata " + liga.getNome() + " já está completo ("
                        + liga.getConfig().vagas() + " vagas)");
            }
        }
        consultas.incluir(liga.getId(), usuarioId, agora());
    }

    /** Opções do mata-mata do pedido, validadas (400 se inválidas, 409 com mais membros que vagas). */
    private static ConfigLiga configMataMata(SalvarLigaRequest r, int membros) {
        if (r.vagas() == null || !VAGAS.contains(r.vagas())) {
            throw invalido("O mata-mata tem 4, 8, 16 ou 32 vagas");
        }
        ConfigLiga config = new ConfigLiga(r.desempate(), r.vagas(), r.rodadaInicial(),
                Objects.requireNonNullElse(r.chaveamento(), Chaveamento.ALEATORIO),
                Objects.requireNonNullElse(r.desempateMataMata(), ConfigLiga.DESEMPATE_MATA_MATA), null);
        if (r.rodadaInicial() == null || r.rodadaInicial() < 1
                || r.rodadaInicial() + config.fases() - 1 > RODADAS_TEMPORADA) {
            throw invalido("Com " + r.vagas() + " vagas são " + config.fases()
                    + " fases: a rodada inicial vai de 1 a " + (RODADAS_TEMPORADA - config.fases() + 1));
        }
        if (membros > r.vagas()) {
            throw conflito("O mata-mata já tem " + membros + " membros: não dá para ter menos vagas");
        }
        return config;
    }

    private Liga travar(Long id) {
        return ligas.travar(id).orElseThrow(LigaService::naoEncontrada);
    }

    private static ResponseStatusException conflito(String mensagem) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensagem);
    }

    private static ResponseStatusException invalido(String mensagem) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
    }

    private Liga doConvite(String token) {
        return ligas.findByConviteHash(LoginLocalService.hash(token))
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Este convite não vale mais. Peça um novo link ao administrador da liga."));
    }

    private Liga buscar(Long id) {
        return ligas.findById(id).orElseThrow(LigaService::naoEncontrada);
    }

    private static RecursoNaoEncontradoException naoEncontrada() {
        return new RecursoNaoEncontradoException("Liga não encontrada");
    }

    private OffsetDateTime agora() {
        return OffsetDateTime.now(relogio);
    }
}
