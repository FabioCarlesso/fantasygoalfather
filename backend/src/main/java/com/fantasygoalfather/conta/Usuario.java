package com.fantasygoalfather.conta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/**
 * Participante da liga. Cadastrado pelo ADMIN (ou criado no primeiro login com Google de um e-mail em
 * {@code APP_ADMIN_EMAILS}). Entra com usuário e senha, depois de ativar a conta pelo link, ou pelo
 * Google, se tiver e-mail cadastrado.
 */
@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, length = 40)
    private String login;

    @Column(unique = true, length = 320)
    private String email;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 1000)
    private String foto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Papel papel;

    @Column(name = "senha_hash", length = 100)
    private String senhaHash;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "tentativas_falhas", nullable = false)
    private int tentativasFalhas;

    @Column(name = "bloqueado_ate")
    private OffsetDateTime bloqueadoAte;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "ultimo_acesso")
    private OffsetDateTime ultimoAcesso;

    protected Usuario() {
        // JPA
    }

    private Usuario(String login, String email, String nome, Papel papel) {
        this.login = login;
        this.email = email;
        this.nome = nome;
        this.papel = papel;
        this.criadoEm = OffsetDateTime.now();
    }

    /** Usuário cadastrado pelo ADMIN (ou pelo admin inicial): ainda não entrou. */
    public static Usuario cadastrado(String login, String email, String nome, Papel papel) {
        return new Usuario(login, email, nome, papel);
    }

    /** Usuário criado no primeiro login com Google (já conta como acesso). */
    public static Usuario doGoogle(String email, String nome, String foto, Papel papel) {
        Usuario usuario = new Usuario(null, email, nome, papel);
        usuario.foto = foto;
        usuario.ultimoAcesso = usuario.criadoEm;
        return usuario;
    }

    /** Login com Google: atualiza a foto e marca o acesso. O nome é do ADMIN e não muda. */
    public void registrarAcessoGoogle(String foto) {
        if (foto != null) {
            this.foto = foto;
        }
        registrarAcesso();
    }

    /** Login bem-sucedido: zera as falhas e marca o acesso. */
    public void registrarAcesso() {
        this.tentativasFalhas = 0;
        this.bloqueadoAte = null;
        this.ultimoAcesso = OffsetDateTime.now();
    }

    /**
     * Conta uma senha errada. Ao chegar a {@code limite}, bloqueia o login local até {@code bloqueioAte}
     * e zera o contador.
     */
    public void registrarFalha(int limite, OffsetDateTime bloqueioAte) {
        this.tentativasFalhas++;
        if (this.tentativasFalhas >= limite) {
            this.tentativasFalhas = 0;
            this.bloqueadoAte = bloqueioAte;
        }
    }

    public boolean bloqueadoEm(OffsetDateTime instante) {
        return bloqueadoAte != null && bloqueadoAte.isAfter(instante);
    }

    public void definirSenha(String senhaHash) {
        this.senhaHash = senhaHash;
        this.tentativasFalhas = 0;
        this.bloqueadoAte = null;
    }

    public void editar(String login, String email, String nome, Papel papel) {
        this.login = login;
        this.email = email;
        this.nome = nome;
        this.papel = papel;
    }

    public void promoverAAdmin() {
        this.papel = Papel.ADMIN;
    }

    public void desativar() {
        this.ativo = false;
    }

    public void reativar() {
        this.ativo = true;
        this.tentativasFalhas = 0;
        this.bloqueadoAte = null;
    }

    public Situacao situacao() {
        if (!ativo) {
            return Situacao.DESATIVADO;
        }
        return ultimoAcesso == null ? Situacao.AGUARDANDO_ATIVACAO : Situacao.ATIVO;
    }

    public boolean temSenha() {
        return senhaHash != null;
    }

    public Long getId() {
        return id;
    }

    public String getLogin() {
        return login;
    }

    public String getEmail() {
        return email;
    }

    public String getNome() {
        return nome;
    }

    public String getFoto() {
        return foto;
    }

    public Papel getPapel() {
        return papel;
    }

    public String getSenhaHash() {
        return senhaHash;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public int getTentativasFalhas() {
        return tentativasFalhas;
    }

    public OffsetDateTime getBloqueadoAte() {
        return bloqueadoAte;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public OffsetDateTime getUltimoAcesso() {
        return ultimoAcesso;
    }

    /** Situação da conta como o ADMIN enxerga. */
    public enum Situacao {
        AGUARDANDO_ATIVACAO,
        ATIVO,
        DESATIVADO
    }
}
