package dev.nosurprise.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Identity headers are produced only by the gateway: client-supplied X-User-Id/X-User-Roles/
 * X-Service-Token are stripped, X-User-Id/X-User-Roles come from the authenticated principal and
 * every request gets a fresh X-Request-Id.
 */
class IdentityHeadersFilterTest {

    private final IdentityHeadersFilter filter = new IdentityHeadersFilter();

    @Test
    void stripsClientIdentityHeadersAndAddsPrincipalIdentity() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/me")
                .header("X-User-Id", "11111111-1111-1111-1111-111111111111")
                .header("X-User-Roles", "ADMIN")
                .header("X-Service-Token", "leaked-service-token")
                .header("X-Request-Id", "client-supplied-request-id")
                .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                .header(HttpHeaders.COOKIE, "refresh_token=refresh-value")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.builder(request)
                .principal(authenticatedUser("5f1b1c1e-6a0f-4d1d-9a5c-2f7a1a0b9c11"))
                .build();

        HttpHeaders headers = filteredHeaders(exchange);

        assertThat(headers.getFirst("X-User-Id")).isEqualTo("5f1b1c1e-6a0f-4d1d-9a5c-2f7a1a0b9c11");
        assertThat(headers.getFirst("X-User-Roles")).isEqualTo("ADMIN,USER");
        assertThat(headers.containsHeader("X-Service-Token")).isFalse();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer access-token");
        assertThat(headers.getFirst(HttpHeaders.COOKIE)).isEqualTo("refresh_token=refresh-value");
        String requestId = headers.getFirst("X-Request-Id");
        assertThat(requestId).isNotBlank().isNotEqualTo("client-supplied-request-id");
        assertThat(UUID.fromString(requestId)).isNotNull();
    }

    @Test
    void anonymousRequestKeepsOnlyAFreshRequestId() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/loan-types")
                .header("X-User-Id", "11111111-1111-1111-1111-111111111111")
                .header("X-User-Roles", "ADMIN")
                .header("X-Service-Token", "leaked-service-token")
                .header("X-Request-Id", "client-supplied-request-id")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        HttpHeaders headers = filteredHeaders(exchange);

        assertThat(headers.containsHeader("X-User-Id")).isFalse();
        assertThat(headers.containsHeader("X-User-Roles")).isFalse();
        assertThat(headers.containsHeader("X-Service-Token")).isFalse();
        String requestId = headers.getFirst("X-Request-Id");
        assertThat(requestId).isNotBlank().isNotEqualTo("client-supplied-request-id");
        assertThat(UUID.fromString(requestId)).isNotNull();
    }

    @Test
    void principalWithoutRoleAuthoritiesDoesNotGetARolesHeader() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/me").build();
        MockServerWebExchange exchange = MockServerWebExchange.builder(request)
                .principal(new UsernamePasswordAuthenticationToken("service-principal", null, List.of()))
                .build();

        HttpHeaders headers = filteredHeaders(exchange);

        assertThat(headers.getFirst("X-User-Id")).isEqualTo("service-principal");
        assertThat(headers.containsHeader("X-User-Roles")).isFalse();
        assertThat(headers.getFirst("X-Request-Id")).isNotBlank();
    }

    /**
     * The filter is a Mono&lt;Void&gt; pipeline, so the stub chain stays subscribed instead of
     * completing: the test inspects the exchange handed to the chain without depending on the
     * completion semantics of the downstream publisher.
     */
    private HttpHeaders filteredHeaders(MockServerWebExchange exchange) {
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        Disposable subscription = filter.filter(exchange, forwardedExchange -> {
            forwarded.compareAndSet(null, forwardedExchange);
            return Mono.never();
        }).subscribe();
        try {
            assertThat(forwarded.get()).as("the chain must be invoked").isNotNull();
            ServerHttpRequest request = forwarded.get().getRequest();
            return request.getHeaders();
        } finally {
            subscription.dispose();
        }
    }

    private static Authentication authenticatedUser(String subject) {
        Jwt jwt = Jwt.withTokenValue("access-token")
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .expiresAt(Instant.parse("2026-01-01T00:15:00Z"))
                .build();
        return new JwtAuthenticationToken(jwt, List.of(
                new SimpleGrantedAuthority("ROLE_USER"),
                new SimpleGrantedAuthority("ROLE_ADMIN")));
    }
}
