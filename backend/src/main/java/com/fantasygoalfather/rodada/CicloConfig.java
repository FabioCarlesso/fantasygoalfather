package com.fantasygoalfather.rodada;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Liga as propriedades {@code app.ciclo.*}. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CicloProperties.class)
class CicloConfig {
}
