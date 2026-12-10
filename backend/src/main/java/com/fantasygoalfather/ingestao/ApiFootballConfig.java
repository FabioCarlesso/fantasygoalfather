package com.fantasygoalfather.ingestao;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Liga as propriedades {@code app.api-football.*}. */
@Configuration
@EnableConfigurationProperties(ApiFootballProperties.class)
class ApiFootballConfig {
}
