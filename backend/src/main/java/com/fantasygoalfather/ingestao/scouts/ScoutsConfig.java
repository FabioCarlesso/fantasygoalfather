package com.fantasygoalfather.ingestao.scouts;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Liga as propriedades {@code app.api-football.scouts.*}. */
@Configuration
@EnableConfigurationProperties(ScoutsProperties.class)
class ScoutsConfig {
}
