package com.fantasygoalfather.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga os jobs agendados ({@code @Scheduled}), como a sincronização diária com a API-Football. */
@Configuration
@EnableScheduling
public class AgendamentoConfig {
}
