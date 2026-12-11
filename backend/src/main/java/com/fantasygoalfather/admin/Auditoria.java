package com.fantasygoalfather.admin;

import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Log de auditoria das ações administrativas ({@code auditoria_admin}). Quem registra é o {@link AuditoriaFilter},
 * para toda escrita em {@code /api/admin/**}.
 */
@Service
public class Auditoria {

    /** Como terminou a ação. */
    public enum Resultado {
        SUCESSO,
        FALHA,
        /** Sem permissão (403): um USER tentou, ou a requisição veio sem o token CSRF. */
        NEGADO
    }

    /** Ação a registrar. {@code usuarioId} nulo: {@code usuario} traz o nome da autenticação. */
    record Acao(Long usuarioId, String usuario, String acao, String caminho, Resultado resultado, int statusHttp,
            String detalhe, long duracaoMs) {
    }

    /** Registro do log. */
    public record RegistroDto(Long id, OffsetDateTime quando, Long usuarioId, String usuario, String acao,
            String caminho, Resultado resultado, int statusHttp, String detalhe, long duracaoMs) {
    }

    private static final Logger log = LoggerFactory.getLogger(Auditoria.class);
    static final String ATRIBUTO_DETALHE = Auditoria.class.getName() + ".detalhe";

    private final JdbcClient jdbc;

    Auditoria(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Acrescenta ao registro da requisição atual o que a ação fez (ex.: "status DUVIDA"). É o único jeito de um
     * dado do corpo chegar ao log: <b>nunca</b> passe senha, token ou link de ativação. Fora de uma requisição
     * não faz nada.
     */
    public static void detalhar(String detalhe) {
        RequestAttributes requisicao = RequestContextHolder.getRequestAttributes();
        if (requisicao != null) {
            requisicao.setAttribute(ATRIBUTO_DETALHE, detalhe, RequestAttributes.SCOPE_REQUEST);
        }
    }

    /** Grava a ação. Nunca lança: uma falha ao auditar não pode desfazer nem esconder a ação, só vira log. */
    void registrar(Acao a) {
        try {
            jdbc.sql("""
                    INSERT INTO auditoria_admin (usuario_id, usuario, acao, caminho, resultado, status_http, detalhe,
                                                 duracao_ms)
                    VALUES (:usuarioId,
                            COALESCE((SELECT left(u.nome || COALESCE(' (' || u.login || ')', ''), 200)
                                      FROM usuario u WHERE u.id = :usuarioId), :usuario),
                            :acao, :caminho, :resultado, :status, :detalhe, :duracao)
                    """)
                    .param("usuarioId", a.usuarioId(), java.sql.Types.BIGINT)
                    .param("usuario", texto(a.usuario(), 200))
                    .param("acao", texto(a.acao(), 300))
                    .param("caminho", texto(a.caminho(), 500))
                    .param("resultado", a.resultado().name())
                    .param("status", a.statusHttp())
                    .param("detalhe", texto(a.detalhe(), 500), java.sql.Types.VARCHAR)
                    .param("duracao", a.duracaoMs())
                    .update();
        } catch (RuntimeException e) {
            log.error("Ação administrativa não registrada na auditoria: {} por {} ({})", a.acao(), a.usuario(),
                    a.statusHttp(), e);
        }
    }

    /** Registros, do mais novo para o mais antigo. {@code resultado} nulo: todos. */
    Page<RegistroDto> listar(Resultado resultado, Pageable pagina) {
        String filtro = resultado == null ? "" : " WHERE resultado = :resultado";
        JdbcClient.StatementSpec consulta = jdbc.sql("SELECT * FROM auditoria_admin" + filtro
                + " ORDER BY id DESC LIMIT :limite OFFSET :deslocamento")
                .param("limite", pagina.getPageSize())
                .param("deslocamento", pagina.getOffset());
        JdbcClient.StatementSpec contagem = jdbc.sql("SELECT COUNT(*) FROM auditoria_admin" + filtro);
        if (resultado != null) {
            consulta = consulta.param("resultado", resultado.name());
            contagem = contagem.param("resultado", resultado.name());
        }
        List<RegistroDto> registros = consulta.query((rs, i) -> new RegistroDto(rs.getLong("id"),
                rs.getObject("quando", OffsetDateTime.class), rs.getObject("usuario_id", Long.class),
                rs.getString("usuario"), rs.getString("acao"), rs.getString("caminho"),
                Resultado.valueOf(rs.getString("resultado")), rs.getInt("status_http"), rs.getString("detalhe"),
                rs.getLong("duracao_ms"))).list();
        return new PageImpl<>(registros, pagina, contagem.query(Long.class).single());
    }

    /** Sem caracteres de controle (o Postgres recusa o nulo) e no tamanho da coluna. */
    private static String texto(String valor, int maximo) {
        if (valor == null) {
            return null;
        }
        String limpo = valor.replaceAll("\\p{Cntrl}", " ");
        return limpo.length() <= maximo ? limpo : limpo.substring(0, maximo);
    }
}
