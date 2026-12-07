package dev.nosurprise.gateway.filter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Internal APIs are not reachable through the edge at all: /internal/** and /api/internal/** answer
 * 404 problem+json before routing, so the /api/** fallback can never proxy them to core.
 */
class InternalPathBlockFilterTest {

    private final InternalPathBlockFilter filter = new InternalPathBlockFilter(new ObjectMapper());

    @ParameterizedTest
    @ValueSource(strings = {
            "/internal",
            "/internal/",
            "/internal/v1/users/1",
            "/api/internal",
            "/api/internal/v1/users/1",
            // Percent-encoded variant must be blocked by the decoded-path check too.
            "/api/%69nternal/v1/users/1"
    })
    void internalPathsAreNotReachableThroughTheEdge(String path) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
        AtomicBoolean routed = new AtomicBoolean();

        filter.filter(exchange, trackedChain(routed)).block();

        assertThat(routed).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(exchange.getResponse().getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"status\":404");
        assertThat(body).contains("\"code\":\"NOT_FOUND\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/me", "/api/admin/users", "/api", "/internals", "/api/internalized"})
    void regularApiPathsAreRouted(String path) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
        AtomicBoolean routed = new AtomicBoolean();

        filter.filter(exchange, trackedChain(routed)).block();

        assertThat(routed).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void trailingSlashDoesNotOpenTheBlockedPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/internal/v1/users/1/").build());
        AtomicBoolean routed = new AtomicBoolean();

        filter.filter(exchange, trackedChain(routed)).block();

        assertThat(routed).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static WebFilterChain trackedChain(AtomicBoolean routed) {
        return exchange -> {
            routed.set(true);
            return Mono.empty();
        };
    }
}
