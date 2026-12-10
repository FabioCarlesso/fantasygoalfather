package com.fantasygoalfather.conta;

import com.fantasygoalfather.conta.LoginLocalService.LinkAcesso;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gestão dos participantes pelo ADMIN: cadastro, edição, desativação e links de acesso.
 * <p>
 * Não há exclusão (para preservar times e histórico), e a liga nunca fica sem um ADMIN ativo.
 */
@Service
public class GestaoUsuariosService {

    private final UsuarioRepository usuarios;
    private final LoginLocalService loginLocal;

    public GestaoUsuariosService(UsuarioRepository usuarios, LoginLocalService loginLocal) {
        this.usuarios = usuarios;
        this.loginLocal = loginLocal;
    }

    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return usuarios.findAllByOrderByNomeAsc();
    }

    /** Cadastra um participante e já gera o link de ativação. */
    @Transactional
    public UsuarioComLink criar(DadosUsuario dados, Long adminId) {
        DadosUsuario d = normalizar(dados);
        if (d.login() != null && usuarios.existsByLogin(d.login())) {
            throw conflito("Já existe um participante com este usuário.");
        }
        if (d.email() != null && usuarios.existsByEmail(d.email())) {
            throw conflito("Já existe um participante com este e-mail.");
        }
        Usuario usuario = salvar(Usuario.cadastrado(d.login(), d.email(), d.nome(), d.papel()));
        LinkAcesso link = loginLocal.gerarLink(usuario, usuarios.getReferenceById(adminId));
        return new UsuarioComLink(usuario, link);
    }

    @Transactional
    public Usuario editar(Long id, DadosUsuario dados, Long adminId) {
        DadosUsuario d = normalizar(dados);
        Usuario usuario = buscar(id);
        if (d.login() != null && !d.login().equals(usuario.getLogin()) && usuarios.existsByLogin(d.login())) {
            throw conflito("Já existe um participante com este usuário.");
        }
        if (d.email() != null && !d.email().equals(usuario.getEmail()) && usuarios.existsByEmail(d.email())) {
            throw conflito("Já existe um participante com este e-mail.");
        }
        if (usuario.getPapel() == Papel.ADMIN && d.papel() != Papel.ADMIN) {
            if (usuario.getId().equals(adminId)) {
                throw conflito("Você não pode tirar o seu próprio papel de ADMIN.");
            }
            exigirOutroAdminAtivo(usuario);
        }
        usuario.editar(d.login(), d.email(), d.nome(), d.papel());
        return salvar(usuario);
    }

    @Transactional
    public Usuario desativar(Long id, Long adminId) {
        Usuario usuario = buscar(id);
        if (usuario.getId().equals(adminId)) {
            throw conflito("Você não pode desativar a sua própria conta.");
        }
        if (usuario.getPapel() == Papel.ADMIN) {
            exigirOutroAdminAtivo(usuario);
        }
        usuario.desativar();
        // Um link pendente não pode voltar a valer se a conta for reativada.
        loginLocal.revogarLinks(usuario);
        return usuario;
    }

    @Transactional
    public Usuario reativar(Long id) {
        Usuario usuario = buscar(id);
        usuario.reativar();
        return usuario;
    }

    /** Novo link de ativação ou de troca de senha; os anteriores deixam de valer. */
    @Transactional
    public UsuarioComLink novoLink(Long id, Long adminId) {
        Usuario usuario = buscar(id);
        if (!usuario.isAtivo()) {
            throw conflito("Reative a conta antes de gerar um link.");
        }
        return new UsuarioComLink(usuario, loginLocal.gerarLink(usuario, usuarios.getReferenceById(adminId)));
    }

    /** Grava já, para que um cadastro simultâneo com o mesmo usuário ou e-mail vire 409, não 500. */
    private Usuario salvar(Usuario usuario) {
        try {
            return usuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException e) {
            throw conflito("Já existe um participante com este usuário ou e-mail.");
        }
    }

    private void exigirOutroAdminAtivo(Usuario admin) {
        long adminsAtivos = usuarios.countByPapelAndAtivoTrue(Papel.ADMIN);
        if (admin.isAtivo() && adminsAtivos <= 1) {
            throw conflito("A liga precisa de pelo menos um ADMIN ativo.");
        }
    }

    private Usuario buscar(Long id) {
        return usuarios.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Participante não encontrado."));
    }

    private static DadosUsuario normalizar(DadosUsuario dados) {
        String login = Identificacao.validarLogin(Identificacao.login(dados.login()));
        String email = Identificacao.email(dados.email());
        if (login == null && email == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o usuário ou o e-mail.");
        }
        String nome = dados.nome() == null ? "" : dados.nome().strip();
        if (nome.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o nome.");
        }
        return new DadosUsuario(nome, login, email, Objects.requireNonNullElse(dados.papel(), Papel.USER));
    }

    private static ResponseStatusException conflito(String mensagem) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensagem);
    }

    /** Campos editáveis pelo ADMIN. Login e e-mail são opcionais, mas um dos dois é obrigatório. */
    public record DadosUsuario(String nome, String login, String email, Papel papel) {}

    public record UsuarioComLink(Usuario usuario, LinkAcesso link) {}
}
