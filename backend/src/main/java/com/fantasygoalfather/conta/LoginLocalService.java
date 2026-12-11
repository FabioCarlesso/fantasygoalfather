package com.fantasygoalfather.conta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Login com usuário (ou e-mail) e senha, e os links de uso único para definir a senha.
 * <p>
 * Não há auto-cadastro nem e-mail: o ADMIN gera o link e manda pelo WhatsApp.
 */
@Service
public class LoginLocalService {

    /** Senhas erradas seguidas até bloquear o login local. */
    public static final int LIMITE_FALHAS = 5;
    public static final Duration TEMPO_BLOQUEIO = Duration.ofMinutes(15);
    public static final Duration VALIDADE_LINK = Duration.ofDays(7);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarios;
    private final TokenAcessoRepository tokens;
    private final Senhas senhas;

    public LoginLocalService(UsuarioRepository usuarios, TokenAcessoRepository tokens, Senhas senhas) {
        this.usuarios = usuarios;
        this.tokens = tokens;
        this.senhas = senhas;
    }

    /**
     * Confere usuário (ou e-mail) e senha. Não lança exceção para que a contagem de falhas seja
     * gravada mesmo quando o login é recusado.
     * <p>
     * Para não revelar quais usuários existem, toda senha errada responde {@link StatusLogin#INVALIDO},
     * com o mesmo custo de BCrypt, inclusive durante o bloqueio. O bloqueio só é informado a quem acerta
     * a senha. O usuário é lido com lock, para que tentativas simultâneas não percam falhas.
     */
    @Transactional
    public ResultadoLogin autenticar(String identificador, String senha) {
        Optional<Usuario> encontrado = travarPorIdentificador(identificador);
        if (encontrado.isEmpty() || !encontrado.get().isAtivo() || !encontrado.get().temSenha()) {
            senhas.simularVerificacao();
            return ResultadoLogin.recusado(StatusLogin.INVALIDO);
        }
        Usuario usuario = encontrado.get();
        OffsetDateTime agora = OffsetDateTime.now();
        boolean senhaConfere = senhas.confere(senha, usuario.getSenhaHash());
        if (usuario.bloqueadoEm(agora)) {
            return ResultadoLogin.recusado(senhaConfere ? StatusLogin.BLOQUEADO : StatusLogin.INVALIDO);
        }
        if (!senhaConfere) {
            usuario.registrarFalha(LIMITE_FALHAS, agora.plus(TEMPO_BLOQUEIO));
            return ResultadoLogin.recusado(StatusLogin.INVALIDO);
        }
        usuario.registrarAcesso();
        return new ResultadoLogin(StatusLogin.OK, usuario);
    }

    /**
     * Gera um link de uso único para o usuário definir a senha. Os links anteriores ainda não usados
     * deixam de valer.
     *
     * @return o token em claro (só existe nesta resposta) e a validade
     */
    @Transactional
    public LinkAcesso gerarLink(Usuario usuario, Usuario criadoPor) {
        tokens.apagarPendentes(usuario);
        String token = novoToken();
        TokenAcesso.Tipo tipo = usuario.temSenha() ? TokenAcesso.Tipo.REDEFINICAO : TokenAcesso.Tipo.ATIVACAO;
        OffsetDateTime expiraEm = OffsetDateTime.now().plus(VALIDADE_LINK);
        tokens.save(new TokenAcesso(usuario, hash(token), tipo, expiraEm, criadoPor));
        return new LinkAcesso(token, expiraEm);
    }

    /** Dono de um link ainda válido (vazio se o link foi usado, expirou, foi trocado ou a conta está desativada). */
    @Transactional(readOnly = true)
    public Optional<Usuario> consultarLink(String token) {
        return tokenValido(token, false).map(TokenAcesso::getUsuario);
    }

    /** Invalida os links pendentes do usuário (ao desativar a conta ou trocar a senha). */
    @Transactional
    public void revogarLinks(Usuario usuario) {
        tokens.apagarPendentes(usuario);
    }

    /**
     * Define a senha pelo link e conta como acesso.
     *
     * @return o usuário, ou vazio se o link não vale mais
     */
    @Transactional
    public Optional<Usuario> ativar(String token, String senha) {
        Senhas.validar(senha);
        Optional<TokenAcesso> valido = tokenValido(token, true);
        if (valido.isEmpty()) {
            return Optional.empty();
        }
        TokenAcesso tokenAcesso = valido.get();
        tokenAcesso.usar();
        Usuario usuario = tokenAcesso.getUsuario();
        usuario.definirSenha(senhas.hash(senha));
        usuario.registrarAcesso();
        // Outros links pendentes da conta deixam de valer.
        tokens.apagarPendentes(usuario);
        return Optional.of(usuario);
    }

    /** Link ainda válido; com {@code travar}, lido com lock de escrita (uso único sob concorrência). */
    private Optional<TokenAcesso> tokenValido(String token, boolean travar) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        String hashToken = hash(token.strip());
        OffsetDateTime agora = OffsetDateTime.now();
        return (travar ? tokens.travarPorHash(hashToken) : tokens.findByHash(hashToken))
                .filter(t -> t.validoEm(agora))
                .filter(t -> t.getUsuario().isAtivo());
    }

    private Optional<Usuario> travarPorIdentificador(String identificador) {
        if (identificador == null || identificador.isBlank()) {
            return Optional.empty();
        }
        return identificador.contains("@")
                ? usuarios.travarPorEmail(Identificacao.email(identificador))
                : usuarios.travarPorLogin(Identificacao.login(identificador));
    }

    public static String novoToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    public enum StatusLogin {
        OK,
        INVALIDO,
        BLOQUEADO
    }

    public record ResultadoLogin(StatusLogin status, Usuario usuario) {
        static ResultadoLogin recusado(StatusLogin status) {
            return new ResultadoLogin(status, null);
        }
    }

    /** Token em claro do link e até quando vale. */
    public record LinkAcesso(String token, OffsetDateTime expiraEm) {}
}
