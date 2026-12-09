package com.fantasygoalfather.conta;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Regras de acesso à liga: quem pode entrar, com qual papel, e a gestão dos convites.
 * <p>
 * Pode entrar quem já tem conta, quem foi convidado ou quem está em {@code app.admin-emails}
 * (env {@code APP_ADMIN_EMAILS}), que entra como ADMIN. Remover um convite não remove a conta
 * de quem já entrou: o convite só vale para o primeiro acesso.
 */
@Service
public class ContaService {

    private final UsuarioRepository usuarios;
    private final ConviteRepository convites;
    private final Set<String> emailsAdmin;

    public ContaService(
            UsuarioRepository usuarios,
            ConviteRepository convites,
            @Value("${app.admin-emails:}") List<String> emailsAdmin) {
        this.usuarios = usuarios;
        this.convites = convites;
        this.emailsAdmin = emailsAdmin.stream()
                .map(ContaService::normalizar)
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Registra o login de um e-mail já verificado pelo Google.
     *
     * @return o usuário (criado no primeiro acesso)
     * @throws NaoConvidadoException se o e-mail não tem conta, convite nem está na lista de admins
     */
    @Transactional
    public Usuario entrar(String email, String nome, String foto) {
        String emailNormalizado = normalizar(email);
        if (emailNormalizado.isEmpty()) {
            throw new NaoConvidadoException(String.valueOf(email));
        }
        String nomeExibicao = (nome == null || nome.isBlank()) ? emailNormalizado : nome.strip();
        boolean admin = emailsAdmin.contains(emailNormalizado);

        Usuario usuario = usuarios.findByEmail(emailNormalizado).orElse(null);
        if (usuario == null) {
            if (!admin && !convites.existsByEmail(emailNormalizado)) {
                throw new NaoConvidadoException(emailNormalizado);
            }
            usuario = new Usuario(emailNormalizado, nomeExibicao, foto, admin ? Papel.ADMIN : Papel.USER);
        } else {
            usuario.registrarAcesso(nomeExibicao, foto);
            if (admin) {
                usuario.promoverAAdmin();
            }
        }
        return usuarios.save(usuario);
    }

    @Transactional(readOnly = true)
    public Usuario buscarPorEmail(String email) {
        return usuarios.findByEmail(normalizar(email))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado"));
    }

    @Transactional(readOnly = true)
    public List<Convite> listarConvites() {
        return convites.findAllByOrderByCriadoEmDesc();
    }

    @Transactional
    public Convite convidar(String email, String emailAdmin) {
        String emailNormalizado = normalizar(email);
        if (convites.existsByEmail(emailNormalizado)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este e-mail já foi convidado");
        }
        Usuario admin = usuarios.findByEmail(normalizar(emailAdmin)).orElse(null);
        return convites.save(new Convite(emailNormalizado, admin));
    }

    @Transactional
    public void removerConvite(Long id) {
        if (!convites.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Convite não encontrado");
        }
        convites.deleteById(id);
    }

    static String normalizar(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
