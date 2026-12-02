package dev.nosurprise.gateway.error;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gateway failures are translated into the platform problem+json format: upstream unreachable is
 * 502, upstream timeout is 504, no route is 404; unknown failures stay 500.
 */
class GatewayErrorHandlerTest {

    private final GatewayErrorHandler handler = new GatewayErrorHandler(new ObjectMapper());

    @Test
    void connectionFailureBecomesBadGateway() {
        MockServerWebExchange exchange = exchange();

        handler.handle(exchange, new RuntimeException("route failed", new ConnectException("connection refused")))
                .block();

        assertProblem(exchange, 502, "DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void jwksRetrievalFailureBecomesServiceUnavailable() {
        MockServerWebExchange exchange = exchange();

        handler.handle(exchange, new RuntimeException("Could not obtain the keys",
                new ConnectException("auth-service:8081 connection refused"))).block();

        // The token may be valid, so this is not 401: Auth is unavailable and the keys are not cached.
        assertProblem(exchange, 503, "DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void unknownHostBecomesBadGateway() {
        MockServerWebExchange exchange = exchange();

        handler.handle(exchange, new RuntimeException("route failed", new UnknownHostException("loan-service")))
                .block();

        assertProblem(exchange, 502, "DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void timeoutBecomesGatewayTimeout() {
        MockServerWebExchange exchange = exchange();

        handler.handle(exchange, new RuntimeException("route failed", new TimeoutException("read timed out")))
                .block();

        assertProblem(exchange, 504, "GATEWAY_TIMEOUT");
    }

    @Test
    void missingRouteBecomesNotFound() {
        MockServerWebExchange exchange = exchange();

        handler.handle(exchange, new ResponseStatusException(HttpStatus.NOT_FOUND, "no route to this path"))
                .block();

        assertProblem(exchange, 404, "NOT_FOUND");
    }

    @Test
    void unexpectedFailureBecomesInternalError() {
        MockServerWebExchange exchange = exchange();

        handler.handle(exchange, new IllegalStateException("boom")).block();

        assertProblem(exchange, 500, "INTERNAL_ERROR");
    }

    private static MockServerWebExchange exchange() {
        return MockServerWebExchange.from(MockServerHttpRequest.get("/api/me").build());
    }

    private static void assertProblem(MockServerWebExchange exchange, int status, String code) {
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.valueOf(status));
        assertThat(exchange.getResponse().getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"status\":" + status);
        assertThat(body).contains("\"code\":\"" + code + "\"");
    }
}
