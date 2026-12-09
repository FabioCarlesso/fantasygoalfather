package com.fantasygoalfather.config;

import com.fantasygoalfather.conta.ContaOidcUserService;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Segurança da API.
 * <p>
 * Login com Google (OAuth2/OIDC) e sessão em cookie HttpOnly. O front chama a API pela mesma
 * origem: em produção o nginx do front faz proxy de {@code /api}, {@code /oauth2},
 * {@code /login/oauth2} e {@code /logout}; em dev o Vite faz o mesmo. Por isso o cookie de sessão
 * pode ser {@code SameSite=Lax} e não há CORS com credenciais.
 * <p>
 * CSRF: token no cookie {@code XSRF-TOKEN} (legível pelo JS), devolvido no cabeçalho
 * {@code X-XSRF-TOKEN} em toda requisição que altera estado.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ContaOidcUserService oidcUserService)
            throws Exception {
        SimpleUrlAuthenticationSuccessHandler sucesso = new SimpleUrlAuthenticationSuccessHandler("/");
        sucesso.setAlwaysUseDefaultTargetUrl(true);

        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2Login(oauth -> oauth
                        // A tela de login é a do front (/login); desliga a página gerada pelo Spring.
                        .loginPage("/login")
                        .userInfoEndpoint(u -> u.oidcUserService(oidcUserService))
                        .successHandler(sucesso)
                        .failureHandler(falhaNoLogin()))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // API: sem sessão responde 401 (o front decide mandar para /login), nunca redireciona.
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }

    /**
     * Volta para a tela de login do front com o motivo da falha. O redirect é relativo: com o proxy
     * e {@code server.forward-headers-strategy}, ele cai no domínio do front.
     */
    static AuthenticationFailureHandler falhaNoLogin() {
        return (request, response, ex) -> {
            boolean naoConvidado = ex instanceof OAuth2AuthenticationException o
                    && ContaOidcUserService.ERRO_NAO_CONVIDADO.equals(o.getError().getErrorCode());
            response.sendRedirect("/login?erro=" + (naoConvidado ? "nao-convidado" : "falha"));
        };
    }

    /**
     * CORS para chamadas diretas ao backend em outra origem (ex.: só o health check).
     * O fluxo autenticado usa a mesma origem via proxy, então não há credenciais em CORS.
     * Origens vêm de {@code app.cors.allowed-origins} (env {@code APP_CORS_ALLOWED_ORIGINS}).
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> origens) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origens.stream().map(String::trim).filter(o -> !o.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /** Nenhum usuário local: evita que o Spring Boot gere um usuário "user" com senha aleatória. */
    @Bean
    UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }
}
