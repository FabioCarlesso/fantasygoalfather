package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.escalacao.EscalacaoDtos.ErroEscalacao;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * Erros de time e escalação no formato Problem Details, com {@code codigo} e, quando há regras violadas, a lista
 * {@code erros} ({@code [{"codigo", "vaga", "atletaId", "mensagem"}]}). O {@code ResponseEntityExceptionHandler}
 * do {@code GlobalExceptionHandler} já serializa o corpo.
 */
public class EscalacaoException extends ErrorResponseException {

    private EscalacaoException(HttpStatus status, String titulo, String detalhe, String codigo,
            List<ErroEscalacao> erros) {
        super(status, problema(status, titulo, detalhe, codigo, erros), null);
    }

    /** 422: a escalação viola uma ou mais regras. */
    static EscalacaoException invalida(List<ErroEscalacao> erros) {
        return new EscalacaoException(HttpStatus.UNPROCESSABLE_ENTITY, "Escalação inválida",
                erros.size() == 1 ? erros.getFirst().mensagem() : "A escalação tem " + erros.size() + " problemas",
                "ESCALACAO_INVALIDA", erros);
    }

    /** 423: mercado fechado, nenhuma alteração é aceita. */
    static EscalacaoException mercadoFechado(int rodada) {
        String detalhe = "O mercado da rodada " + rodada + " está fechado: a escalação não pode mais ser alterada";
        return new EscalacaoException(HttpStatus.LOCKED, "Mercado fechado", detalhe,
                RegraEscalacao.MERCADO_FECHADO.name(),
                List.of(new ErroEscalacao(RegraEscalacao.MERCADO_FECHADO, null, null, detalhe)));
    }

    /** 403: escalação de outro time com o mercado da rodada ainda aberto. */
    static EscalacaoException oculta(int rodada) {
        return new EscalacaoException(HttpStatus.FORBIDDEN, "Escalação oculta",
                "A escalação de outros times da rodada " + rodada + " só aparece depois do fechamento do mercado",
                "ESCALACAO_OCULTA", null);
    }

    /** 404: o usuário ainda não criou o time. */
    static EscalacaoException semTime() {
        return new EscalacaoException(HttpStatus.NOT_FOUND, "Time não encontrado",
                "Você ainda não criou seu time", "TIME_INEXISTENTE", null);
    }

    /** 409: outro time já usa o nome. */
    static EscalacaoException nomeEmUso(String nome) {
        return new EscalacaoException(HttpStatus.CONFLICT, "Nome em uso",
                "Já existe um time chamado " + nome, "NOME_EM_USO", null);
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe, String codigo,
            List<ErroEscalacao> erros) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setTitle(titulo);
        problema.setProperty("codigo", codigo);
        if (erros != null) {
            problema.setProperty("erros", erros);
        }
        return problema;
    }
}
