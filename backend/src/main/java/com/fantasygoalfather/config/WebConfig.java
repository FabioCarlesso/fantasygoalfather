package com.fantasygoalfather.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;

/**
 * Páginas serializadas num formato estável: {@code {"content": [...], "page": {"size", "number",
 * "totalElements", "totalPages"}}}, em vez da estrutura interna do {@code PageImpl}.
 */
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class WebConfig {
}
