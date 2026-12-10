package com.fantasygoalfather.conta;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Admin inicial criado na subida a partir de APP_ADMIN_USUARIO e APP_ADMIN_SENHA. */
@SpringBootTest(properties = {"app.admin-inicial.usuario=Dono", "app.admin-inicial.senha=senha-inicial-1"})
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional
class AdminInicialTests {

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private Senhas senhas;

    @Autowired
    private LoginLocalService loginLocal;

    @Test
    void criaOAdminNaSubidaEEleEntraComASenha() {
        Usuario dono = usuarios.findByLogin("dono").orElseThrow();

        assertThat(dono.getPapel()).isEqualTo(Papel.ADMIN);
        assertThat(dono.getEmail()).isNull();
        assertThat(loginLocal.autenticar("dono", "senha-inicial-1").status()).isEqualTo(LoginLocalService.StatusLogin.OK);
    }

    @Test
    void naoSobrescreveOAdminExistente() {
        Usuario dono = usuarios.findByLogin("dono").orElseThrow();
        dono.definirSenha(senhas.hash("senha-trocada-1"));
        usuarios.flush();

        new AdminInicial(usuarios, senhas, "dono", "senha-inicial-1").run(new DefaultApplicationArguments());

        assertThat(usuarios.findAll()).filteredOn(u -> "dono".equals(u.getLogin())).hasSize(1);
        assertThat(senhas.confere("senha-trocada-1", usuarios.findByLogin("dono").orElseThrow().getSenhaHash()))
                .isTrue();
    }

    @Test
    void renomearOLoginDoAdminNaoFazCriarOutro() {
        Usuario dono = usuarios.findByLogin("dono").orElseThrow();
        dono.editar("garela", null, "Garela", Papel.ADMIN);
        usuarios.flush();

        new AdminInicial(usuarios, senhas, "dono", "senha-inicial-1").run(new DefaultApplicationArguments());

        assertThat(usuarios.findByLogin("dono")).isEmpty();
    }

    @Test
    void senhaFracaNaoCriaAdmin() {
        new AdminInicial(usuarios, senhas, "fraco", "123").run(new DefaultApplicationArguments());

        assertThat(usuarios.findByLogin("fraco")).isEmpty();
    }
}
