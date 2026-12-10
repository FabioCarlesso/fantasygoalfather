package com.fantasygoalfather.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;
import org.springframework.data.web.config.PageableHandlerMethodArgumentResolverCustomizer;

/**
 * Páginas serializadas num formato estável: {@code {"content": [...], "page": {"size", "number",
 * "totalElements", "totalPages"}}}, em vez da estrutura interna do {@code PageImpl}.
 */
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class WebConfig {

    /**
     * Limite de itens por página ({@code ?size=}). O {@code @EnableSpringDataWebSupport} desliga a
     * autoconfiguração do Spring Boot, que aplicaria {@code spring.data.web.pageable.max-page-size}: sem isto,
     * valeria o padrão do Spring Data (2000).
     */
    @Bean
    PageableHandlerMethodArgumentResolverCustomizer limiteDePagina(
            @Value("${spring.data.web.pageable.max-page-size:200}") int maximo) {
        return resolver -> resolver.setMaxPageSize(maximo);
    }
}
