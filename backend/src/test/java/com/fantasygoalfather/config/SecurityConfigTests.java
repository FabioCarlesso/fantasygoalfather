package com.fantasygoalfather.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * Garante as regras da configuração de segurança temporária: só health e docs são públicos.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class SecurityConfigTests {

    @Autowired
    private TestRestTemplate rest;

    @Test
    void requisicaoSemAutenticacaoEmOutraRotaEhNegada() {
        ResponseEntity<String> resposta = rest.getForEntity("/api/qualquer-coisa", String.class);

        assertThat(resposta.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    @Test
    void endpointsSensiveisDoActuatorNaoSaoPublicos() {
        ResponseEntity<String> resposta = rest.getForEntity("/actuator/env", String.class);

        assertThat(resposta.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    @Test
    void swaggerUiEhPublico() {
        ResponseEntity<String> resposta = rest.getForEntity("/swagger-ui/index.html", String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
