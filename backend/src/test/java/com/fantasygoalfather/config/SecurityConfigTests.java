package com.fantasygoalfather.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fantasygoalfather.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * Garante as regras básicas de segurança: só health e docs são públicos e o CORS do health check funciona.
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

    @Test
    void frontendLocalPodeConsultarHealthViaCors() {
        HttpHeaders cabecalhos = new HttpHeaders();
        cabecalhos.setOrigin("http://localhost:5173");

        ResponseEntity<String> resposta = rest.exchange(
                "/actuator/health", HttpMethod.GET, new HttpEntity<>(cabecalhos), String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resposta.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://localhost:5173");
    }

    @Test
    void preflightDoFrontendLocalEhAceito() {
        HttpHeaders cabecalhos = new HttpHeaders();
        cabecalhos.setOrigin("http://localhost:5173");
        cabecalhos.setAccessControlRequestMethod(HttpMethod.GET);

        ResponseEntity<String> resposta = rest.exchange(
                "/actuator/health", HttpMethod.OPTIONS, new HttpEntity<>(cabecalhos), String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resposta.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://localhost:5173");
    }

    @Test
    void origemNaoAutorizadaEhRecusada() {
        HttpHeaders cabecalhos = new HttpHeaders();
        cabecalhos.setOrigin("https://site-qualquer.example");

        ResponseEntity<String> resposta = rest.exchange(
                "/actuator/health", HttpMethod.GET, new HttpEntity<>(cabecalhos), String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(resposta.getHeaders().getAccessControlAllowOrigin()).isNull();
    }

    /**
     * Por HTTP real (e não MockMvc): o {@code csrf()} do spring-security-test troca o repositório de tokens
     * do contexto compartilhado e mascararia este comportamento.
     */
    @Test
    void respostaGravaCookieCsrfLegivelPeloFront() {
        ResponseEntity<String> resposta = rest.getForEntity("/actuator/health", String.class);

        assertThat(resposta.getHeaders().get(HttpHeaders.SET_COOKIE))
                .anySatisfy(cookie -> assertThat(cookie).startsWith("XSRF-TOKEN=").doesNotContainIgnoringCase("HttpOnly"));
    }
}
