package com.fantasygoalfather.admin;

import com.fantasygoalfather.admin.Auditoria.Acao;
import com.fantasygoalfather.admin.Auditoria.Resultado;
import com.fantasygoalfather.conta.UsuarioLogado;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UrlPathHelper;

/**
 * Registra na {@link Auditoria} toda escrita em {@code /api/admin/**}, com sucesso, com falha ou recusada. Fica na
 * cadeia do Spring Security, antes do CSRF e da autorização, para ver também o 403.
 * <p>
 * Só lê método, rota, usuário e status: nunca o corpo da requisição ou da resposta, nem a query string (podem ter
 * senha, token ou link de ativação). O motivo da falha só é gravado quando é um texto do próprio app
 * ({@link ResponseStatusException}); das demais exceções vai só o tipo, porque a mensagem pode repetir o corpo.
 * Requisição anônima (401) não é ação de ninguém e não é registrada.
 */
public class AuditoriaFilter extends OncePerRequestFilter {

    private static final Set<String> LEITURA = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final String PREFIXO = "/api/admin";

    private final Auditoria auditoria;

    public AuditoriaFilter(Auditoria auditoria) {
        this.auditoria = auditoria;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return LEITURA.contains(request.getMethod()) || !caminho(request).startsWith(PREFIXO);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long inicio = System.nanoTime();
        Exception falha = null;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            falha = e;
            throw e;
        } finally {
            registrar(request, response, falha, Duration.ofNanos(System.nanoTime() - inicio).toMillis());
        }
    }

    private void registrar(HttpServletRequest request, HttpServletResponse response, Exception falha,
            long duracaoMs) {
        Authentication quem = SecurityContextHolder.getContext().getAuthentication();
        if (quem == null || quem instanceof AnonymousAuthenticationToken) {
            return;
        }
        int status = falha == null ? response.getStatus() : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        Resultado resultado = status == HttpServletResponse.SC_FORBIDDEN ? Resultado.NEGADO
                : status >= HttpServletResponse.SC_BAD_REQUEST ? Resultado.FALHA : Resultado.SUCESSO;
        String caminho = caminho(request);
        // Rota do controller (com {id} no lugar dos valores); sem ela (403, 404), o próprio caminho.
        Object rota = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        Long usuarioId = quem.getPrincipal() instanceof UsuarioLogado logado ? logado.id() : null;
        auditoria.registrar(new Acao(usuarioId, usuarioId == null ? quem.getName() : "Usuário " + usuarioId,
                request.getMethod() + " " + (rota == null ? caminho : rota), caminho, resultado, status,
                detalhe(request, falha, resultado), duracaoMs));
    }

    private static String detalhe(HttpServletRequest request, Exception falha, Resultado resultado) {
        if (resultado == Resultado.SUCESSO) {
            return (String) request.getAttribute(Auditoria.ATRIBUTO_DETALHE);
        }
        Object causa = falha != null ? falha : request.getAttribute(DispatcherServlet.EXCEPTION_ATTRIBUTE);
        if (causa instanceof ResponseStatusException e) {
            return e.getReason();
        }
        return causa == null ? null : causa.getClass().getSimpleName();
    }

    private static String caminho(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }
}
