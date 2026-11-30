package dev.nosurprise.gateway.filter;

import dev.nosurprise.gateway.error.ErrorCode;
import dev.nosurprise.gateway.error.ProblemJson;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

/**
 * Internal APIs must never be reachable through the edge: /internal/** and /api/internal/** answer
 * 404 before routing, otherwise the /api/** fallback could proxy internal calls outside.
 * nginx denies /internal/ and /api/internal/ as the second layer.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InternalPathBlockFilter implements WebFilter {

    private final ObjectMapper objectMapper;

    public InternalPathBlockFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String rawPath = exchange.getRequest().getURI().getRawPath();
        // Percent-encoded variants (/api/%69nternal/..., also double-encoded) must not slip through.
        boolean internal = isInternal(rawPath) || isInternal(exchange.getRequest().getPath().pathWithinApplication().value());
        String decoded = rawPath;
        for (int i = 0; i < 2 && !internal && decoded != null; i++) {
            String next = org.springframework.web.util.UriUtils.decode(decoded, java.nio.charset.StandardCharsets.UTF_8);
            if (next.equals(decoded)) {
                break;
            }
            decoded = next;
            internal = isInternal(decoded);
        }
        if (internal) {
            return ProblemJson.write(objectMapper, exchange, HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "not found");
        }
        return chain.filter(exchange);
    }

    static boolean isInternal(String path) {
        if (path == null) {
            return false;
        }
        return path.equals("/internal") || path.startsWith("/internal/")
                || path.equals("/api/internal") || path.startsWith("/api/internal/");
    }
}
