package com.fantasygoalfather.conta;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cria o primeiro ADMIN na subida, a partir de {@code APP_ADMIN_USUARIO} e {@code APP_ADMIN_SENHA}, se a
 * liga ainda não tem nenhum ADMIN (nem um usuário com esse login). As variáveis só valem nessa primeira
 * vez: depois de trocar a senha pelo app, podem ser removidas. Nunca altera um usuário existente, e
 * renomear o login do admin não faz a próxima subida criar outro.
 */
@Component
class AdminInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInicial.class);

    private final UsuarioRepository usuarios;
    private final Senhas senhas;
    private final String login;
    private final String senha;

    AdminInicial(
            UsuarioRepository usuarios,
            Senhas senhas,
            @Value("${app.admin-inicial.usuario:}") String login,
            @Value("${app.admin-inicial.senha:}") String senha) {
        this.usuarios = usuarios;
        this.senhas = senhas;
        this.login = login;
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(login) || !StringUtils.hasText(senha)) {
            return;
        }
        String loginNormalizado;
        String senhaHash;
        try {
            loginNormalizado = Identificacao.validarLogin(Identificacao.login(login));
            senhaHash = senhas.hash(senha);
        } catch (ResponseStatusException e) {
            log.error("Admin inicial não criado: APP_ADMIN_USUARIO/APP_ADMIN_SENHA inválidos ({})", e.getReason());
            return;
        }
        if (usuarios.existsByPapel(Papel.ADMIN) || usuarios.existsByLogin(loginNormalizado)) {
            return;
        }
        Usuario admin = Usuario.cadastrado(loginNormalizado, null, loginNormalizado, Papel.ADMIN);
        admin.definirSenha(senhaHash);
        usuarios.save(admin);
        log.info("Admin inicial '{}' criado. Troque a senha pelo app e remova APP_ADMIN_SENHA.", loginNormalizado);
    }
}
