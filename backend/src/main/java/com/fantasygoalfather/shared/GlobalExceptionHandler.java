package com.fantasygoalfather.shared;

import com.fantasygoalfather.observabilidade.AlertasUnicos;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Tratamento global de erros no formato Problem Details (RFC 9457).
 * <p>
 * Exceções padrão do Spring MVC são tratadas pela classe-base; qualquer exceção não prevista
 * vira um 500 genérico, sem expor stack trace nem mensagem interna ao cliente, e gera um alerta
 * (no máximo um por tipo de exceção a cada hora).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final AlertasUnicos alertas;

    public GlobalExceptionHandler(AlertasUnicos alertas) {
        this.alertas = alertas;
    }

    /** Ordenação por um campo inexistente (ex.: {@code ?sort=foo}). */
    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail handleOrdenacaoInvalida(PropertyReferenceException ex) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Campo de ordenação inválido: " + ex.getPropertyName());
        problema.setTitle("Requisição inválida");
        return problema;
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleGenerico(Exception ex, HttpServletRequest requisicao) throws Exception {
        // Deixa o Spring Security cuidar de 401/403.
        if (ex instanceof AuthenticationException || ex instanceof AccessDeniedException) {
            throw ex;
        }
        log.error("Erro não tratado", ex);
        String tipo = ex.getClass().getName();
        alertas.enviarUmaVez(
                "erro500:" + tipo + ":" + Instant.now().truncatedTo(ChronoUnit.HOURS),
                "Erro não tratado na API (" + requisicao.getMethod() + " " + requisicao.getRequestURI() + "): "
                        + ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage()));
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "Ocorreu um erro inesperado. Tente novamente mais tarde.");
        problema.setTitle("Erro interno");
        return problema;
    }
}
