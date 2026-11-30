package dev.nosurprise.config;

import dev.nosurprise.auth.service.JwtProperties;
import dev.nosurprise.auth.web.OAuth2AuthenticationSuccessHandler;
import dev.nosurprise.common.problem.ErrorCode;
import dev.nosurprise.common.problem.ProblemJson;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.security.config.Customizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Безопасность (§7): stateless resource server (JWT, Nimbus, HS256, секрет из JWT_SECRET).
 * Публичные: /api/calc/**, /api/offers, /api/auth/**, /actuator/health/**;
 * /api/admin/** — ROLE_ADMIN; остальное (включая /actuator/prometheus) — аутентифицированные.
 * 401/403 — ProblemDetail (RFC 7807) с полем code, сериализуется Boot-овым ObjectMapper (§9).
 * OAuth2 login и logout-all — вне этапа, не реализуются. Никаких отключений
 * security и небезопасных fallback-конфигураций.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${app.metrics.username:}")
    private String metricsUsername;

    @Value("${app.metrics.password:}")
    private String metricsPassword;

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService metricsUserDetailsService(PasswordEncoder encoder) {
        if (metricsUsername == null || metricsUsername.isBlank()
                || metricsPassword == null || metricsPassword.isBlank()) {
            return new InMemoryUserDetailsManager();
        }
        UserDetails user = User.withUsername(metricsUsername)
                .password(encoder.encode(metricsPassword))
                .roles("METRICS")
                .build();
        return new InMemoryUserDetailsManager(user);
    }

    /** HS256-декодер Nimbus: тот же секрет, что и TokenService при генерации (§7). */
    @Bean
    JwtDecoder jwtDecoder(JwtProperties properties) {
        SecretKey key = new SecretKeySpec(
                properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain metricsFilterChain(HttpSecurity http, PasswordEncoder passwordEncoder, ObjectMapper objectMapper,
                                           @Value("${app.metrics.user:}") String metricsUser,
                                           @Value("${app.metrics.password:}") String metricsPassword) throws Exception {
        HttpSecurity chain = http
                .securityMatcher("/actuator/prometheus", "/actuator/metrics/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        if (metricsUser.isBlank() || metricsPassword.isBlank()) {
            // Креды не заданы → метрики закрыты совсем (дефолт). Health остаётся публичным (основная цепочка).
            chain.authorizeHttpRequests(auth -> auth.anyRequest().denyAll())
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(new ProblemEntryPoint(objectMapper)));
            return chain.build();
        }
        // Basic только для метрик: in-memory пользователь из env (METRICS_USER / METRICS_PASSWORD).
        UserDetails metrics = User.withUsername(metricsUser)
                .password(passwordEncoder.encode(metricsPassword))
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
    SecurityFilterChain filterChain(HttpSecurity http, Environment env,
                                    ObjectProvider<OAuth2AuthenticationSuccessHandler> successHandlerProvider,
                                    ObjectMapper objectMapper) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/calc/**", "/api/offers", "/api/auth/**").permitAll()
                // типы займов и калькулятор публичны (MICROLOANS.md §4.6)
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/loan-types").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/loans/quote").permitAll()
                .requestMatchers("/actuator/health/**").permitAll()
                .requestMatchers("/oauth2/authorization/**", "/login/oauth2/**").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .httpBasic(Customizer.withDefaults());

        // OAuth2 login включается только профилем oauth (application-oauth.yml).
        if (java.util.Arrays.asList(env.getActiveProfiles()).contains("oauth")) {
            OAuth2AuthenticationSuccessHandler handler = successHandlerProvider.getIfAvailable();
            if (handler != null) {
                http.oauth2Login(oauth2 -> oauth2
                        .successHandler(handler)
                        // Отказ пользователя или ошибка провайдера — назад на страницу входа фронта.
                        .failureHandler((request, response, ex) ->
                                response.sendRedirect("/login?oauthError=failed")));
            } else {
                http.oauth2Login(Customizer.withDefaults());
            }
        }

        http
            .oauth2ResourceServer(oauth2 -> oauth2
                // невалидный JWT — не «отсутствие аутентификации», отдельный failure-handler ресурсного сервера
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

    /** 401: нет/невалидный JWT — ProblemDetail code=UNAUTHORIZED. */
    static final class ProblemEntryPoint implements AuthenticationEntryPoint {

        private final ObjectMapper objectMapper;

        ProblemEntryPoint(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public void commence(HttpServletRequest request, HttpServletResponse response,
                             AuthenticationException ex) throws IOException {
            writeProblem(objectMapper, response, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED,
                    "authentication required: missing or invalid access token");
        }
    }

    /** 403: аутентифицирован, но нет роли (например, не ADMIN на /api/admin/**). */
    static final class ProblemAccessDeniedHandler implements AccessDeniedHandler {

        private final ObjectMapper objectMapper;

        ProblemAccessDeniedHandler(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response,
                           AccessDeniedException ex) throws IOException {
            writeProblem(objectMapper, response, HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN,
                    "insufficient permissions for this resource");
        }
    }

    /** ProblemDetail сериализуется Jackson'ом через ProblemJson — без конкатенации (§9). */
    private static void writeProblem(ObjectMapper objectMapper, HttpServletResponse response, HttpStatus status,
                                     ErrorCode code, String detail) throws IOException {
        ProblemJson.write(objectMapper, response, status, detail, Map.of("code", code.name()));
    }
}
