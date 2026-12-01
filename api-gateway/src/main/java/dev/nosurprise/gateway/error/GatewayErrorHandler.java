package dev.nosurprise.gateway.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;

/**
 * Gateway-level failures are answered in the platform error format: upstream unavailable → 502,
 * gateway timeout → 504, no route → 404, everything else → 500. Upstream error responses
 * themselves are passed through untouched.
 */
@Component
@Order(-2)
public class GatewayErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);

    private final ObjectMapper objectMapper;

    public GatewayErrorHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }
        if (ex instanceof ResponseStatusException statusException) {
            return respond(exchange, statusException.getStatusCode().value(), statusException.getReason());
        }
        if (isKeyRetrievalFailure(ex)) {
            // Auth is down and the JWKS is not cached: the access token may be valid, so answer 503, not 401/502.
            log.warn("authorization keys are unavailable: {}", ex.getMessage());
            return ProblemJson.write(objectMapper, exchange, HttpStatus.SERVICE_UNAVAILABLE,
                    ErrorCode.DEPENDENCY_UNAVAILABLE, "authorization keys are unavailable, try again later");
        }
        if (hasCause(ex, TimeoutException.class) || ex.getClass().getName().contains("TimeoutException")) {
            log.warn("gateway timeout: {}", ex.getMessage());
            return ProblemJson.write(objectMapper, exchange, HttpStatus.GATEWAY_TIMEOUT,
                    ErrorCode.GATEWAY_TIMEOUT, "upstream did not respond in time");
        }
        if (ex.getClass().getName().contains("NotFoundException")) {
            return ProblemJson.write(objectMapper, exchange, HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND,
                    "not found");
        }
        if (hasCause(ex, ConnectException.class) || hasCause(ex, UnknownHostException.class)
                || ex instanceof IOException || hasCause(ex, IOException.class)) {
            log.warn("upstream is unavailable: {}", ex.getMessage());
            return ProblemJson.write(objectMapper, exchange, HttpStatus.BAD_GATEWAY,
                    ErrorCode.DEPENDENCY_UNAVAILABLE, "upstream service is unavailable");
        }
        log.error("unexpected gateway error", ex);
        return ProblemJson.write(objectMapper, exchange, HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_ERROR, "unexpected error");
    }

    private Mono<Void> respond(ServerWebExchange exchange, int status, String detail) {
        HttpStatus httpStatus = HttpStatus.resolve(status);
        if (httpStatus == null) {
            httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        ErrorCode code = switch (httpStatus.value()) {
            case 401 -> ErrorCode.UNAUTHORIZED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 429 -> ErrorCode.RATE_LIMITED;
            case 502, 503 -> ErrorCode.DEPENDENCY_UNAVAILABLE;
            case 504 -> ErrorCode.GATEWAY_TIMEOUT;
            default -> httpStatus.is5xxServerError() ? ErrorCode.INTERNAL_ERROR : ErrorCode.NOT_FOUND;
        };
        return ProblemJson.write(objectMapper, exchange, httpStatus, code,
                detail == null ? httpStatus.getReasonPhrase() : detail);
    }

    private static boolean hasCause(Throwable ex, Class<? extends Throwable> type) {
        for (Throwable current = ex; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    /**
     * JWKS retrieval failed (auth-service is down and the keys are not cached). Spring Security wraps
     * the Nimbus error without a dedicated type, so the message identifies it.
     */
    static boolean isKeyRetrievalFailure(Throwable ex) {
        for (Throwable current = ex; current != null; current = current.getCause()) {
            String name = current.getClass().getName();
            String message = current.getMessage();
            if (name.contains("RemoteKeySourceException")
                    || (message != null && message.contains("Could not obtain the keys"))) {
                return true;
            }
        }
        return false;
    }
}
