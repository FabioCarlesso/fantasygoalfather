package com.fantasygoalfather;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * Teste de integração do esqueleto: contexto sobe com Postgres real, Flyway aplica a baseline e
 * o health check é público mostrando o banco.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class FantasyGoalfatherApplicationTests {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private Flyway flyway;

    @Test
    void contextoSobeEFlywayAplicaBaseline() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1");
    }

    @Test
    void healthCheckEhPublicoEMostraBancoUp() {
        ResponseEntity<String> resposta = rest.getForEntity("/actuator/health", String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resposta.getBody()).contains("\"status\":\"UP\"").contains("\"db\"");
    }

    @Test
    void documentacaoOpenApiEhPublica() {
        ResponseEntity<String> resposta = rest.getForEntity("/v3/api-docs", String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resposta.getBody()).contains("fantasygoalfather API");
    }
}
