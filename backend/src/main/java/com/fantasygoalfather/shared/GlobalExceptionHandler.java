package com.fantasygoalfather.shared;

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
 * vira um 500 genérico, sem expor stack trace nem mensagem interna ao cliente.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Ordenação por um campo inexistente (ex.: {@code ?sort=foo}). */
    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail handleOrdenacaoInvalida(PropertyReferenceException ex) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Campo de ordenação inválido: " + ex.getPropertyName());
        problema.setTitle("Requisição inválida");
        return problema;
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleGenerico(Exception ex) throws Exception {
        // Deixa o Spring Security cuidar de 401/403.
        if (ex instanceof AuthenticationException || ex instanceof AccessDeniedException) {
            throw ex;
        }
        log.error("Erro não tratado", ex);
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "Ocorreu um erro inesperado. Tente novamente mais tarde.");
        problema.setTitle("Erro interno");
        return problema;
    }
}
