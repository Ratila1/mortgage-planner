package dev.nosurprise.gateway.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RFC 7807 response writer for WebFlux filters and handlers. Properties (such as {@code code})
 * go to the top level of the JSON body, matching the servlet services.
 */
public final class ProblemJson {

    private ProblemJson() {
    }

    public static Mono<Void> write(ObjectMapper objectMapper, ServerWebExchange exchange, HttpStatus status,
                                   ErrorCode code, String detail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", status.getReasonPhrase());
        body.put("status", status.value());
        body.put("detail", detail);
        body.put("code", code.name());
        byte[] bytes = objectMapper.writeValueAsBytes(body);
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
    }
}
