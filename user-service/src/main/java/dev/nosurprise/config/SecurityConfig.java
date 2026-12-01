package dev.nosurprise.config;

import dev.nosurprise.common.problem.ErrorCode;
import dev.nosurprise.common.problem.ProblemJson;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Security: stateless resource server (RS256 via JWKS, issuer/audience validated), a separate
 * chain for the internal API authenticated by X-Service-Token, and a basic-auth chain for metrics.
 * Public: only /actuator/health/**. /api/admin/** requires ROLE_ADMIN; everything else needs a JWT.
 * 401/403 are ProblemDetail responses with a code.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** RS256 decoder bound to Auth's JWKS; issuer and audience are validated on every token. */
    @Bean
    JwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
                          @Value("${app.jwt.issuer}") String issuer,
                          @Value("${app.jwt.audience}") String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience() != null
                && jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token",
                        "required audience is missing", null));
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                List.of(issuerValidator, audienceValidator)));
        return decoder;
    }

    /** Metrics: basic auth when credentials are configured, otherwise deny all. Health stays public. */
    @Bean
    @Order(1)
    SecurityFilterChain metricsFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                           @Value("${app.metrics.user:}") String metricsUser,
                                           @Value("${app.metrics.password:}") String metricsPassword) throws Exception {
        HttpSecurity chain = http
                .securityMatcher("/actuator/prometheus", "/actuator/metrics/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        if (metricsUser.isBlank() || metricsPassword.isBlank()) {
            chain.authorizeHttpRequests(auth -> auth.anyRequest().denyAll())
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(new ProblemEntryPoint(objectMapper)));
            return chain.build();
        }
        UserDetails metrics = User.withUsername(metricsUser)
                .password(passwordEncoder().encode(metricsPassword))
                .roles("METRICS")
                .build();
        chain
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .userDetailsService(new InMemoryUserDetailsManager(metrics))
                .httpBasic(Customizer.withDefaults());
        return chain.build();
    }

    /** Service-to-service endpoints: X-Service-Token instead of a user JWT. */
    @Bean
    @Order(0)
    SecurityFilterChain internalFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                            @Value("${app.service.token:}") String serviceToken) throws Exception {
        ProblemEntryPoint entryPoint = new ProblemEntryPoint(objectMapper);
        http
                .securityMatcher("/internal/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority("ROLE_SERVICE"))
                .addFilterBefore(new ServiceTokenFilter(serviceToken, entryPoint),
                        org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint));
        return http.build();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/me", "/api/me/**").authenticated()
                        .requestMatchers("/api/me/**").authenticated()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Internal calls are handled by the dedicated chain; never expose them as user API.
                        .requestMatchers("/internal/**").denyAll()
                        .anyRequest().authenticated())
                .addFilterAfter(new GatewayIdentityFilter(objectMapper), BearerTokenAuthenticationFilter.class)
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(new ProblemEntryPoint(objectMapper))
                        .accessDeniedHandler(new ProblemAccessDeniedHandler(objectMapper))
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new ProblemEntryPoint(objectMapper))
                        .accessDeniedHandler(new ProblemAccessDeniedHandler(objectMapper)));
        return http.build();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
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
                             AuthenticationException ex) throws IOException {
            ProblemJson.write(objectMapper, response, HttpStatus.UNAUTHORIZED, "authentication required: "
                    + "missing or invalid access token", Map.of("code", ErrorCode.UNAUTHORIZED.name()));
        }
    }

    static final class ProblemAccessDeniedHandler implements AccessDeniedHandler {

        private final ObjectMapper objectMapper;

        ProblemAccessDeniedHandler(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response,
                           AccessDeniedException ex) throws IOException {
            ProblemJson.write(objectMapper, response, HttpStatus.FORBIDDEN,
                    "insufficient permissions for this resource",
                    Map.of("code", ErrorCode.FORBIDDEN.name()));
        }
    }
}
