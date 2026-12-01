package dev.nosurprise.auth.ratelimit;

import dev.nosurprise.common.problem.ErrorCode;
import dev.nosurprise.common.problem.ProblemJson;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Rate limit of the auth endpoints by client IP (forward-headers-strategy makes getRemoteAddr()
 * the client address behind nginx). Answer: 429 + Retry-After + RATE_LIMITED. Redis failure is
 * fail-closed for auth: 503 RATE_LIMIT_UNAVAILABLE — without limits password/OTP brute force is open.
 * verify-email and resend are not limited (unchanged behaviour, accepted risk).
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    static final String LOGIN_PATH = "/api/auth/login";
    static final String REGISTER_PATH = "/api/auth/register";
    static final String LINK_REQUEST_PATH = "/api/auth/login-link";
    static final String LINK_CONSUME_PATH = "/api/auth/login-link/consume";
    static final String REFRESH_PATH = "/api/auth/refresh";
    static final String LOGOUT_PATH = "/api/auth/logout";
    static final Set<String> AUTH_LIMIT_PATHS =
            Set.of(LOGIN_PATH, REGISTER_PATH, LINK_REQUEST_PATH, LINK_CONSUME_PATH, REFRESH_PATH, LOGOUT_PATH);

    private final RateLimiter limiter;
    private final RateLimitAuthProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimiter limiter, RateLimitAuthProperties properties, ObjectMapper objectMapper) {
        this.limiter = limiter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod())
                || !AUTH_LIMIT_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        String scope = scope(uri);
        int limit = limit(uri);
        String principal = sanitize(request.getRemoteAddr());
        RateLimitDecision decision;
        try {
            decision = limiter.tryAcquire(scope, principal, limit);
        } catch (RuntimeException ex) {
            log.warn("rate limiter unavailable, rejecting auth request: {}", principal, ex);
            writeServiceUnavailable(response);
            return;
        }
        if (decision.allowed()) {
            chain.doFilter(request, response);
            return;
        }
        response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
        ProblemJson.write(objectMapper, response, HttpStatus.TOO_MANY_REQUESTS,
                "rate limit exceeded: too many requests, try again later",
                Map.of("code", ErrorCode.RATE_LIMITED.name()));
    }

    private static String scope(String uri) {
        return switch (uri) {
            case LOGIN_PATH -> RateLimiter.SCOPE_AUTH_LOGIN;
            case REGISTER_PATH -> RateLimiter.SCOPE_AUTH_REGISTER;
            case LINK_REQUEST_PATH -> RateLimiter.SCOPE_AUTH_LINK_REQUEST;
            case LINK_CONSUME_PATH -> RateLimiter.SCOPE_AUTH_LINK_CONSUME;
            case REFRESH_PATH -> RateLimiter.SCOPE_AUTH_REFRESH;
            case LOGOUT_PATH -> RateLimiter.SCOPE_AUTH_LOGOUT;
            default -> throw new IllegalStateException("unexpected auth path: " + uri);
        };
    }

    private int limit(String uri) {
        return switch (uri) {
            case LOGIN_PATH -> properties.getLoginPerMinute();
            case REGISTER_PATH -> properties.getRegisterPerMinute();
            case LINK_REQUEST_PATH -> properties.getLinkRequestPerMinute();
            case LINK_CONSUME_PATH -> properties.getLinkConsumePerMinute();
            case REFRESH_PATH -> properties.getRefreshPerMinute();
            case LOGOUT_PATH -> properties.getLogoutPerMinute();
            default -> throw new IllegalStateException("unexpected auth path: " + uri);
        };
    }

    private void writeServiceUnavailable(HttpServletResponse response) throws IOException {
        ProblemJson.write(objectMapper, response, HttpStatus.SERVICE_UNAVAILABLE,
                "rate limiter is unavailable, try again later",
                Map.of("code", ErrorCode.RATE_LIMIT_UNAVAILABLE.name()));
    }

    private static String sanitize(String principal) {
        return principal == null ? "null" : principal.replaceAll("[\\r\\n\\t]", "_");
    }
}
