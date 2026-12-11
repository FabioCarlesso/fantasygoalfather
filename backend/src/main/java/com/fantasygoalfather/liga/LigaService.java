package com.fantasygoalfather.liga;

import com.fantasygoalfather.conta.LoginLocalService;
import com.fantasygoalfather.conta.Papel;
import com.fantasygoalfather.conta.UsuarioLogado;
import com.fantasygoalfather.conta.UsuarioRepository;
import com.fantasygoalfather.liga.LigaDtos.ConviteDto;
import com.fantasygoalfather.liga.LigaDtos.LigaAdminDto;
import com.fantasygoalfather.liga.LigaDtos.LigaDto;
import com.fantasygoalfather.liga.LigaDtos.MembroDto;
import com.fantasygoalfather.liga.LigaDtos.SalvarLigaRequest;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ligas e seus membros: gestão pelo ADMIN e a entrada pelo link de convite.
 * <p>
 * O link é de uso compartilhado (o mesmo para o grupo inteiro), há no máximo um por liga e o ADMIN o revoga ou
 * troca quando quiser. Como no link de ativação, só o SHA-256 do token fica no banco.
 */
@Service
@Transactional(readOnly = true)
public class LigaService {

    private final LigaRepository ligas;
    private final ConsultasLiga consultas;
    private final UsuarioRepository usuarios;
    private final Clock relogio;

    LigaService(LigaRepository ligas, ConsultasLiga consultas, UsuarioRepository usuarios, Clock relogio) {
        this.ligas = ligas;
        this.consultas = consultas;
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
        return new ConviteDto(liga.getId(), liga.getNome(), consultas.contarMembros(liga.getId()),
                consultas.ehMembro(liga.getId(), usuarioId));
    }

    /** Entra na liga pelo link de convite (idempotente para quem já é membro). */
    @Transactional
    public LigaDto entrar(String token, Long usuarioId) {
        Liga liga = doConvite(token);
        consultas.incluir(liga.getId(), usuarioId, agora());
        return dto(liga);
    }

    // ---------------------------------------------------------------- ADMIN

    public List<LigaAdminDto> listar() {
        return ligas.findAllByOrderByIdAsc().stream().map(this::adminDto).toList();
    }

    /** Cria a liga de pontos corridos; quem cria já entra como membro. */
    @Transactional
    public LigaAdminDto criar(SalvarLigaRequest request, Long adminId) {
        Liga liga = ligas.saveAndFlush(new Liga(request.nome().strip(), TipoLiga.PONTOS_CORRIDOS,
                new ConfigLiga(request.desempate()), adminId, agora()));
        consultas.incluir(liga.getId(), adminId, agora());
        return adminDto(liga);
    }

    /** Edita o nome e, se informado, o desempate (nulo mantém o atual). */
    @Transactional
    public LigaAdminDto editar(Long id, SalvarLigaRequest request) {
        Liga liga = buscar(id);
        liga.editar(request.nome().strip(),
                request.desempate() == null ? liga.getConfig() : new ConfigLiga(request.desempate()));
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
        buscar(id);
        if (!usuarios.existsById(usuarioId)) {
            throw new RecursoNaoEncontradoException("Participante " + usuarioId + " não encontrado");
        }
        consultas.incluir(id, usuarioId, agora());
        return consultas.membros(id);
    }

    @Transactional
    public void remover(Long id, Long usuarioId) {
        buscar(id);
        consultas.remover(id, usuarioId);
    }

    // ---------------------------------------------------------------- apoio

    LigaDto dto(Liga liga) {
        return new LigaDto(liga.getId(), liga.getNome(), liga.getTipo(), liga.getConfig().desempate(),
                consultas.contarMembros(liga.getId()));
    }

    private LigaAdminDto adminDto(Liga liga) {
        return new LigaAdminDto(liga.getId(), liga.getNome(), liga.getTipo(), liga.getConfig().desempate(),
                consultas.contarMembros(liga.getId()), liga.getConviteCriadoEm() != null, liga.getConviteCriadoEm());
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
