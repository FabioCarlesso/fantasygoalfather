package com.fantasygoalfather.conta;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Confere no banco, a cada requisição, o usuário da sessão (Google ou usuário e senha):
 * <ul>
 *   <li>conta desativada ou inexistente: encerra a sessão e a requisição segue como anônima (401);</li>
 *   <li>conta ativa: troca a autenticação da requisição por um {@link UsuarioLogado} com o papel atual.</li>
 * </ul>
 * Assim desativar ou rebaixar alguém vale já na requisição seguinte, sem esperar a sessão expirar.
 * A troca vale só para a requisição: a sessão guarda a autenticação original.
 */
public class SessaoUsuarioFilter extends OncePerRequestFilter {

    private final UsuarioRepository usuarios;

    public SessaoUsuarioFilter(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao != null && autenticacao.isAuthenticated() && reconhece(autenticacao)) {
            Optional<Usuario> usuario = resolver(autenticacao).filter(Usuario::isAtivo);
            SecurityContext contexto = SecurityContextHolder.createEmptyContext();
            if (usuario.isPresent()) {
                contexto.setAuthentication(autenticar(usuario.get()));
            } else {
                HttpSession sessao = request.getSession(false);
                if (sessao != null) {
                    sessao.invalidate();
                }
            }
            SecurityContextHolder.setContext(contexto);
        }
        chain.doFilter(request, response);
    }

    /** Autenticação canônica de um usuário ativo, com o papel atual como authority. */
    public static Authentication autenticar(Usuario usuario) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioLogado(usuario.getId(), usuario.getPapel()),
                null,
                List.of(new SimpleGrantedAuthority(usuario.getPapel().authority())));
    }

    /**
     * Só os dois logins do app (usuário e senha, Google). Outros tipos passam sem mudança: em produção não
     * existem (httpBasic e formLogin estão desligados) e nos testes são os usuários fictícios do
     * {@code @WithMockUser}.
     */
    private static boolean reconhece(Authentication autenticacao) {
        Object principal = autenticacao.getPrincipal();
        return principal instanceof UsuarioLogado || principal instanceof OAuth2User;
    }

    private Optional<Usuario> resolver(Authentication autenticacao) {
        Object principal = autenticacao.getPrincipal();
        if (principal instanceof UsuarioLogado logado) {
            return usuarios.findById(logado.id());
        }
        if (principal instanceof OAuth2User google) {
            String email = Identificacao.email(google.getAttribute("email"));
            return email == null ? Optional.empty() : usuarios.findByEmail(email);
        }
        return Optional.empty();
    }
}
