package com.fantasygoalfather.ingestao;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cache bruto das respostas da API-Football (tabela {@code api_resposta}): guarda a última resposta
 * válida de cada endpoint + parâmetros, sem alteração. É a fonte da verdade dos dados importados.
 */
@Component
class ApiRespostaCache {

    /** Resposta guardada e quando foi buscada. */
    record Entrada(String corpo, Instant buscadoEm) {
    }

    private final JdbcTemplate jdbc;

    ApiRespostaCache(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Entrada> buscar(String endpoint, String parametros) {
        return jdbc.query(
                "SELECT corpo::text AS corpo, buscado_em FROM api_resposta WHERE endpoint = ? AND parametros = ?",
                (rs, i) -> new Entrada(rs.getString("corpo"), rs.getTimestamp("buscado_em").toInstant()),
                endpoint, parametros).stream().findFirst();
    }

    void gravar(String endpoint, String parametros, String corpo, Instant buscadoEm) {
        jdbc.update("""
                INSERT INTO api_resposta (endpoint, parametros, corpo, buscado_em) VALUES (?, ?, CAST(? AS jsonb), ?)
                ON CONFLICT (endpoint, parametros)
                DO UPDATE SET corpo = EXCLUDED.corpo, buscado_em = EXCLUDED.buscado_em
                """, endpoint, parametros, corpo, Timestamp.from(buscadoEm));
    }
}
