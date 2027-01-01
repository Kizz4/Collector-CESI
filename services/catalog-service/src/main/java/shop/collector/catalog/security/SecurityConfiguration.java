package shop.collector.catalog.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import shop.collector.catalog.errors.Problems;
import tools.jackson.databind.json.JsonMapper;

/** Les droits par rôle. Le propriétaire d'un article se vérifie dans les services. Tout ce qui n'est pas listé est refusé. */
@Configuration
public class SecurityConfiguration {

    private static final String SELLER = "SELLER";

    @Bean
    SecurityFilterChain api(HttpSecurity http, JsonMapper json) throws Exception {
        AuthenticationEntryPoint unauthenticated = (request, response, refusal) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            write(response, json, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentification requise");
        };
        AccessDeniedHandler forbidden = (request, response, refusal) ->
                write(response, json, HttpStatus.FORBIDDEN, "FORBIDDEN", "Accès refusé");
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categories", "/api/articles", "/api/articles/*",
                                "/api/articles/*/photos/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/articles").hasRole(SELLER)
                        .requestMatchers("/api/me/**").hasRole(SELLER)
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Port de gestion (8081), que l'entrée ne publie pas.
                        .requestMatchers("/actuator/health/**", "/actuator/prometheus").permitAll()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(unauthenticated)
                        .accessDeniedHandler(forbidden))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthenticated)
                        .accessDeniedHandler(forbidden))
                // Le jeton est dans un en-tête, pas dans un cookie : pas de CSRF possible, pas de session.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .build();
    }

    private static void write(HttpServletResponse response, JsonMapper json, HttpStatus status, String code, String title)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write(json.writeValueAsBytes(Problems.of(status, code, title)));
    }
}
