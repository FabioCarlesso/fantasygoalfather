package com.fantasygoalfather.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadados da documentação OpenAPI (Swagger UI em /swagger-ui/index.html).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI fantasyGoalfatherOpenApi(@Value("${app.version:0.0.1-SNAPSHOT}") String versao) {
        return new OpenAPI().info(new Info()
                .title("fantasygoalfather API")
                .description("API do fantasy game privado do Brasileirão")
                .version(versao));
    }
}
