package dev.nosurprise.mortgage.config;

import dev.nosurprise.mortgage.security.ServiceTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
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
import java.util.List;
import java.util.Map;

/**
 * Безопасность mortgage-service (§доступ за шлюзом):
 * - цепочка с порядком 0: внутренние эндпоинты /api/internal/** — только X-Service-Token;
 * - цепочка с порядком 1: остальное — валидация пользовательского JWT через JWKS (RS256),
 *   userId берётся только из sub токена.
 * 401/403 — ProblemDetail (RFC 7807) с полем code.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    @Order(0)
    SecurityFilterChain internalFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                            @Value("${app.mortgage.service-token:}") String serviceToken) throws Exception {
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
                                    @Value("${app.mortgage.issuer:}") String issuer,
                                    @Value("${app.mortgage.audience:mortgage-planner}") String audience) throws Exception {

        JwtDecoder jwtDecoder = buildJwtDecoder(jwkSetUri, issuer, audience);

        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/api/offers").permitAll() // публичный список офферов
                        .requestMatchers("/api/calc/**").permitAll() // публичный калькулятор и стресс-тест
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

    private JwtDecoder buildJwtDecoder(String jwkSetUri, String issuer, String audience) {
        if (jwkSetUri == null || jwkSetUri.isBlank()) {
            throw new IllegalStateException("spring.security.oauth2.resourceserver.jwt.jwk-set-uri must be configured");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        String expectedIssuer = issuer;
        String expectedAudience = audience;
        OAuth2TokenValidator<Jwt> validator = jwt -> {
            // Jwt.getIssuer() возвращает java.net.URL, поэтому сравниваем строковый claim "iss".
            String actualIssuer = jwt.getClaimAsString("iss");
            if (!expectedIssuer.equals(actualIssuer)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_issuer", "Invalid issuer", null));
            }
            if (expectedAudience != null && !expectedAudience.isBlank() &&
                    (jwt.getAudience() == null || !jwt.getAudience().contains(expectedAudience))) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_audience", "Invalid audience", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
        decoder.setJwtValidator(validator);
        return decoder;
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter rolesConverter = new JwtGrantedAuthoritiesConverter();
        rolesConverter.setAuthoritiesClaimName("roles");
        rolesConverter.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesConverter);
        return converter;
    }

    static final class ProblemEntryPoint implements AuthenticationEntryPoint {

        private final ObjectMapper objectMapper;

        ProblemEntryPoint(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public void commence(HttpServletRequest request, HttpServletResponse response,
                             org.springframework.security.core.AuthenticationException ex) throws IOException {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/problem+json");
            response.getWriter().write(objectMapper.writeValueAsString(
                    Map.of("type", "about:blank", "title", "Unauthorized",
                            "status", HttpStatus.UNAUTHORIZED.value(),
                            "detail", "authentication required: missing or invalid access token",
                            "code", "UNAUTHORIZED")));
        }
    }
}