package com.fantasygoalfather.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Login com Google opcional: o client só é registrado com {@code GOOGLE_CLIENT_ID} definido. Sem ele o
 * app sobe (inclusive em produção), só com o login por usuário e senha, e o botão do Google some.
 */
@Configuration
@ConditionalOnExpression("'${app.google.client-id:}'.trim() != ''")
public class GoogleLoginConfig {

    @Bean
    ClientRegistrationRepository clientRegistrationRepository(
            @Value("${app.google.client-id}") String clientId,
            @Value("${app.google.client-secret:}") String clientSecret) {
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId.strip())
                .clientSecret(clientSecret.strip())
                .scope("openid", "profile", "email")
                .build());
    }
}
