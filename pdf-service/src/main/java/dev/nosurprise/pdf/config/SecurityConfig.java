package dev.nosurprise.pdf.config;

import dev.nosurprise.pdf.security.ServiceTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

/**
 * Безопасность pdf-service (§доступ за шлюзом):
 * - цепочка с порядком 0: внутренние эндпоинты /api/internal/** — только X-Service-Token;
 * - цепочка с порядком 1: остальное — валидация пользовательского JWT через JWKS (RS256),
 *   userId берётся только из sub токена.
 * - тестовый режим: если задан app.test-token, принимает его как валидный JWT (для dev).
 * 401/403 — ProblemDetail (RFC 7807) с полем code.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    @Order(0)
    SecurityFilterChain internalFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                            @Value("${app.pdf.service-token:}") String serviceToken) throws Exception {
        AuthenticationEntryPoint entryPoint = new ProblemEntryPoint(objectMapper);
        http
                .securityMatcher("/api/internal/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority("ROLE_SERVICE"))
                .addFilterBefore(new ServiceTokenFilter(serviceToken, entryPoint),
                        org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint));
        return http.build();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http,
                                    @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri:}") String jwkSetUri,
                                    @Value("${app.test-token:}") String testToken) throws Exception {
        
        JwtDecoder jwtDecoder = buildJwtDecoder(jwkSetUri, testToken);
        
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new ProblemEntryPoint(new ObjectMapper()))
                        .accessDeniedHandler((request, response, accessDenied) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType("application/problem+json");
                            response.getWriter().write(new ObjectMapper().writeValueAsString(
                                    Map.of("type", "about:blank", "title", "Forbidden",
                                            "status", HttpStatus.FORBIDDEN.value(),
                                            "detail", "insufficient permissions", "code", "FORBIDDEN")));
                        }));
        return http.build();
    }

    private JwtDecoder buildJwtDecoder(String jwkSetUri, String testToken) {
        // Продакшн: JWKS имеет приоритет над тестовым токеном, чтобы тестовый
        // декодер не мог случайно включиться в production-среде.
        if (jwkSetUri != null && !jwkSetUri.isBlank()) {
            return NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        }
        // Тестовый токен из env — только для dev/test, когда JWKS не задан.
        if (testToken != null && !testToken.isBlank()) {
            return new TestJwtDecoder(testToken);
        }
        throw new IllegalStateException("Neither app.test-token nor spring.security.oauth2.resourceserver.jwt.jwk-set-uri configured");
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter rolesConverter = new JwtGrantedAuthoritiesConverter();
        rolesConverter.setAuthoritiesClaimName("roles");
        rolesConverter.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesConverter);
        return converter;
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * Простой декодер для тестового токена — принимает только один заданный токен.
     */
    static class TestJwtDecoder implements JwtDecoder {
        private final String expectedToken;

        TestJwtDecoder(String expectedToken) {
            this.expectedToken = expectedToken;
        }

        @Override
        public Jwt decode(String token) {
            if (!expectedToken.equals(token)) {
                throw new org.springframework.security.oauth2.jwt.BadJwtException("Invalid test token");
            }
            // Создаём минимальный валидный JWT с sub = test-user
            return Jwt.withTokenValue(expectedToken)
                    .header("alg", "none")
                    .header("typ", "JWT")
                    .claim("sub", "00000000-0000-0000-0000-000000000001")
                    .claim("roles", new String[]{"ROLE_USER", "ROLE_ADMIN"})
                    .build();
        }
    }

    static final class ProblemEntryPoint implements org.springframework.security.web.AuthenticationEntryPoint {

        private final ObjectMapper objectMapper;

        ProblemEntryPoint(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public void commence(HttpServletRequest request, HttpServletResponse response,
                             org.springframework.security.core.AuthenticationException ex) throws IOException {
            response.setStatus(org.springframework.http.HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/problem+json");
            response.getWriter().write(objectMapper.writeValueAsString(
                    Map.of("type", "about:blank", "title", "Unauthorized",
                            "status", org.springframework.http.HttpStatus.UNAUTHORIZED.value(),
                            "detail", "authentication required: missing or invalid access token",
                            "code", "UNAUTHORIZED")));
        }
    }
}
