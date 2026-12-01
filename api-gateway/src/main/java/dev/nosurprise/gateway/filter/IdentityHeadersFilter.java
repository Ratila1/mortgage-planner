package dev.nosurprise.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class IdentityHeadersFilter implements GlobalFilter, Ordered {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String SERVICE_TOKEN = "X-Service-Token";
    public static final String REQUEST_ID = "X-Request-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .map(principal -> withIdentity(exchange, principal))
                .switchIfEmpty(Mono.just(withoutIdentity(exchange)))
                .flatMap(chain::filter);
    }

    private ServerWebExchange withIdentity(ServerWebExchange exchange, java.security.Principal principal) {
        String userId = principal.getName();
        String roles = "";
        if (principal instanceof Authentication authentication) {
            roles = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(authority -> authority.startsWith("ROLE_"))
                    .map(authority -> authority.substring("ROLE_".length()))
                    .sorted()
                    .collect(Collectors.joining(","));
        }
        String finalRoles = roles;
        return exchange.mutate().request(cleanedRequest(exchange, headers -> {
            headers.set(USER_ID, userId);
            if (!finalRoles.isEmpty()) {
                headers.set(USER_ROLES, finalRoles);
            }
        })).build();
    }

    private ServerWebExchange withoutIdentity(ServerWebExchange exchange) {
        return exchange.mutate().request(cleanedRequest(exchange, headers -> { })).build();
    }

    private ServerHttpRequest cleanedRequest(ServerWebExchange exchange,
                                             java.util.function.Consumer<org.springframework.http.HttpHeaders> extra) {
        ServerHttpRequest request = exchange.getRequest().mutate().headers(headers -> {
            headers.remove(USER_ID);
            headers.remove(USER_ROLES);
            headers.remove(SERVICE_TOKEN);
            headers.remove(REQUEST_ID);
            headers.set(REQUEST_ID, UUID.randomUUID().toString());
            extra.accept(headers);
        }).build();
        return request;
    }

    @Override
    public int getOrder() {
        return 1;
    }
}
