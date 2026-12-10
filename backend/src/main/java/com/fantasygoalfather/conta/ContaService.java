package com.fantasygoalfather.conta;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Conta do usuário logado e regras do login com Google.
 * <p>
 * Pelo Google entra quem tem usuário <b>ativo</b> com aquele e-mail (cadastrado pelo ADMIN) ou quem
 * está em {@code app.admin-emails} (env {@code APP_ADMIN_EMAILS}), que entra como ADMIN.
 */
@Service
public class ContaService {

    private final UsuarioRepository usuarios;
    private final Senhas senhas;
    private final LoginLocalService loginLocal;
    private final Set<String> emailsAdmin;

    public ContaService(
            UsuarioRepository usuarios,
            Senhas senhas,
            LoginLocalService loginLocal,
            @Value("${app.admin-emails:}") List<String> emailsAdmin) {
        this.usuarios = usuarios;
        this.senhas = senhas;
        this.loginLocal = loginLocal;
        this.emailsAdmin = emailsAdmin.stream()
                .map(Identificacao::email)
                .filter(e -> e != null)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Registra o login de um e-mail já verificado pelo Google.
     *
     * @return o usuário (criado no primeiro acesso de um e-mail da lista de admins)
     * @throws NaoConvidadoException se o e-mail não tem usuário ativo nem está na lista de admins
     */
    @Transactional
    public Usuario entrarComGoogle(String email, String nome, String foto) {
        String emailNormalizado = Identificacao.email(email);
        if (emailNormalizado == null) {
            throw new NaoConvidadoException(String.valueOf(email), false);
        }
        boolean admin = emailsAdmin.contains(emailNormalizado);

        Usuario usuario = usuarios.findByEmail(emailNormalizado).orElse(null);
        if (usuario == null) {
            if (!admin) {
                throw new NaoConvidadoException(emailNormalizado, false);
            }
            String nomeExibicao = (nome == null || nome.isBlank()) ? emailNormalizado : nome.strip();
            return usuarios.save(Usuario.doGoogle(emailNormalizado, nomeExibicao, foto, Papel.ADMIN));
        }
        if (!usuario.isAtivo()) {
            throw new NaoConvidadoException(emailNormalizado, true);
        }
        usuario.registrarAcessoGoogle(foto);
        if (admin) {
            usuario.promoverAAdmin();
        }
        return usuario;
    }

    @Transactional(readOnly = true)
    public Usuario buscar(Long id) {
        return usuarios.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado"));
    }

    /**
     * Troca a senha do próprio usuário. Quem já tem senha precisa informar a atual; quem só entrava
     * pelo Google define a primeira.
     */
    @Transactional
    public void trocarSenha(Long id, String senhaAtual, String novaSenha) {
        Usuario usuario = buscar(id);
        if (usuario.temSenha() && !senhas.confere(senhaAtual, usuario.getSenhaHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A senha atual não confere.");
        }
        usuario.definirSenha(senhas.hash(novaSenha));
        // Um link de troca de senha ainda pendente não vale mais.
        loginLocal.revogarLinks(usuario);
    }
}
