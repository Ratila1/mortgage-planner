package dev.nosurprise.auth.config;

import dev.nosurprise.auth.web.OAuth2AuthenticationSuccessHandler;
import dev.nosurprise.common.problem.ErrorCode;
import dev.nosurprise.common.problem.ProblemJson;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

/**
 * Security of Auth: public auth endpoints and OAuth2 login, no user JWT resource server.
 * Sessions are Redis-backed (Spring Session) only for the OAuth2 handshake. Metrics are protected
 * by basic auth when configured. 401/403 are ProblemDetail with a code.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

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
                .password(org.springframework.security.crypto.factory.PasswordEncoderFactories
                        .createDelegatingPasswordEncoder().encode(metricsPassword))
                .roles("METRICS")
                .build();
        chain
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .userDetailsService(new InMemoryUserDetailsManager(metrics))
                .httpBasic(Customizer.withDefaults());
        return chain.build();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, Environment env, ObjectMapper objectMapper,
                                    ObjectProvider<OAuth2AuthenticationSuccessHandler> successHandler) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                // OAuth2 login needs an HTTP session (Spring Session Redis); everything is stateless otherwise.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**", "/oauth2/**", "/login/oauth2/**").permitAll()
                        .requestMatchers("/actuator/health/**", "/error").permitAll()
                        .anyRequest().denyAll())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new ProblemEntryPoint(objectMapper))
                        .accessDeniedHandler(new ProblemAccessDeniedHandler(objectMapper)));

        if (Arrays.asList(env.getActiveProfiles()).contains("oauth")) {
            OAuth2AuthenticationSuccessHandler handler = successHandler.getIfAvailable();
            if (handler != null) {
                http.oauth2Login(oauth2 -> oauth2
                        .successHandler(handler)
                        .failureHandler((request, response, ex) ->
                                response.sendRedirect("/login?oauthError=failed")));
            } else {
                http.oauth2Login(Customizer.withDefaults());
            }
        }
        return http.build();
    }

    static final class ProblemEntryPoint implements AuthenticationEntryPoint {

        private final ObjectMapper objectMapper;

        ProblemEntryPoint(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public void commence(HttpServletRequest request, HttpServletResponse response,
                             AuthenticationException ex) throws IOException {
            ProblemJson.write(objectMapper, response, HttpStatus.UNAUTHORIZED,
                    "authentication required", Map.of("code", ErrorCode.UNAUTHORIZED.name()));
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
