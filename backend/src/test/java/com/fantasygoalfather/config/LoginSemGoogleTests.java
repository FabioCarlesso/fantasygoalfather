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
 * Perfil de produção sem GOOGLE_CLIENT_ID: o app sobe só com usuário e senha. As variáveis do Postgres do
 * Railway são fictícias (o datasource vem do Testcontainers).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "app.google.client-id=",
            "PGHOST=ignorado",
            "PGDATABASE=ignorado",
            "PGUSER=ignorado",
            "PGPASSWORD=ignorado"
        })
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("prod")
class LoginSemGoogleTests {

    @Autowired
    private TestRestTemplate rest;

    @Test
    void sobeEmProducaoSemGoogleEInformaQueEleEstaDesligado() {
        ResponseEntity<String> opcoes = rest.getForEntity("/api/auth/opcoes", String.class);

        assertThat(opcoes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(opcoes.getBody()).contains("\"google\":false");
    }

    @Test
    void fluxoDoGoogleNaoExiste() {
        ResponseEntity<String> resposta = rest.getForEntity("/oauth2/authorization/google", String.class);

        assertThat(resposta.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.NOT_FOUND);
    }
}
