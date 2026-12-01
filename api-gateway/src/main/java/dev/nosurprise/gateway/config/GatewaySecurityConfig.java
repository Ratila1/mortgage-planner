package dev.nosurprise.gateway.config;

import dev.nosurprise.gateway.error.ErrorCode;
import dev.nosurprise.gateway.error.ProblemJson;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.userdetails.MapReactiveUserDetailsService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * Edge security: the access token is validated against Auth's JWKS (signature, exp, iss, aud,
 * 60 s clock skew) and the roles claim maps to ROLE_*. Public paths are the auth endpoints,
 * the public calculator/offers/loan-type endpoints, OAuth and health. /api/admin/** needs ADMIN.
 * Invalid tokens on public paths still yield 401 (the frontend never sends Bearer to /api/auth/*).
 */
@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    @Bean
    ReactiveJwtDecoder reactiveJwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.audience}") String audience) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience() != null
                && jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token",
                        "required audience is missing", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(issuerValidator, audienceValidator)));
        return decoder;
    }

    @Bean
    @Order(1)
    SecurityWebFilterChain metricsFilterChain(ServerHttpSecurity http, ObjectMapper objectMapper,
                                              @Value("${app.metrics.user:}") String metricsUser,
                                              @Value("${app.metrics.password:}") String metricsPassword) {
        ServerHttpSecurity chain = http
                .securityMatcher(org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers
                        .pathMatchers("/actuator/prometheus", "/actuator/metrics/**"))
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable);
        if (metricsUser.isBlank() || metricsPassword.isBlank()) {
            chain.httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                    .authorizeExchange(auth -> auth.anyExchange().denyAll())
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint(objectMapper)));
            return chain.build();
        }
        UserDetails metricsUserDetails = User.withUsername(metricsUser)
                .password(PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(metricsPassword))
                .roles("METRICS")
                .build();
        ReactiveAuthenticationManager manager =
                new org.springframework.security.authentication.UserDetailsRepositoryReactiveAuthenticationManager(
                        new MapReactiveUserDetailsService(metricsUserDetails));
        chain.authenticationManager(manager)
                .authorizeExchange(auth -> auth.anyExchange().authenticated())
                .httpBasic(basic -> {
                });
        return chain.build();
    }

    @Bean
    @Order(2)
    SecurityWebFilterChain apiFilterChain(ServerHttpSecurity http, ObjectMapper objectMapper) {
        ServerAuthenticationEntryPoint entryPoint = entryPoint(objectMapper);
        ServerAccessDeniedHandler accessDenied = (exchange, ex) -> ProblemJson.write(objectMapper, exchange,
                HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "insufficient permissions for this resource");
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(auth -> auth
                        .pathMatchers("/actuator/health/**").permitAll()
                        .pathMatchers(HttpMethod.GET, "/api/loan-types").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/loans/quote").permitAll()
                        .pathMatchers("/api/auth/**", "/api/calc/**", "/api/offers",
                                "/oauth2/**", "/login/oauth2/**").permitAll()
                        .pathMatchers("/internal/**", "/api/internal/**").denyAll()
                        .pathMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDenied)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDenied));
        return http.build();
    }

    private static ServerAuthenticationEntryPoint entryPoint(ObjectMapper objectMapper) {
        return (exchange, ex) -> {
            if (isJwksUnavailable(ex)) {
                // Auth is down and the keys are not cached yet: 503, not 401 — the token may be valid.
                return ProblemJson.write(objectMapper, exchange, HttpStatus.SERVICE_UNAVAILABLE,
                        ErrorCode.DEPENDENCY_UNAVAILABLE, "authorization keys are unavailable, try again later");
            }
            return ProblemJson.write(objectMapper, exchange, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED,
                    "authentication required: missing or invalid access token");
        };
    }

    /** True when the failure is a JWKS retrieval problem rather than an invalid token. */
    static boolean isJwksUnavailable(Throwable ex) {
        for (Throwable current = ex; current != null; current = current.getCause()) {
            if (current instanceof ConnectException || current instanceof UnknownHostException
                    || current instanceof TimeoutException
                    || current.getClass().getName().contains("RemoteKeySourceException")) {
                return true;
            }
        }
        return false;
    }

    private static org.springframework.core.convert.converter.Converter<Jwt,
            reactor.core.publisher.Mono<org.springframework.security.authentication.AbstractAuthenticationToken>>
    jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter rolesConverter = new JwtGrantedAuthoritiesConverter();
        rolesConverter.setAuthoritiesClaimName("roles");
        rolesConverter.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesConverter);
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }
}
