package dev.nosurprise.auth.ratelimit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Fixed-window counter in Redis: key ratelimit:{scope}:{ip}, INCR + EXPIRE on the first request.
 * Scopes keep the limits of different endpoints independent. Redis failure propagates so the
 * filter can fail closed.
 */
@Component
public class RateLimiter {

    private static final RedisScript<Long> INCR_WINDOW = RedisScript.of(
            """
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """,
            Long.class);

    public static final String SCOPE_AUTH_LOGIN = "auth-login";
    public static final String SCOPE_AUTH_LINK_CONSUME = "auth-link-consume";
    public static final String SCOPE_AUTH_REGISTER = "auth-register";
    public static final String SCOPE_AUTH_LINK_REQUEST = "auth-link-request";
    public static final String SCOPE_AUTH_REFRESH = "auth-refresh";
    public static final String SCOPE_AUTH_LOGOUT = "auth-logout";

    private final StringRedisTemplate redis;
    private final Duration window;

    public RateLimiter(StringRedisTemplate redis, RateLimitAuthProperties properties) {
        this.redis = redis;
        this.window = properties.getWindow();
    }

    public RateLimitDecision tryAcquire(String scope, String principal, int limitPerWindow) {
        String key = "ratelimit:" + scope + ":" + principal;
        Long count = redis.execute(INCR_WINDOW, List.of(key), Long.toString(window.toSeconds()));
        if (count == null) {
            throw new IllegalStateException("redis INCR returned null for " + key);
        }
        if (count <= limitPerWindow) {
            return RateLimitDecision.allow();
        }
        return RateLimitDecision.limited(retryAfterSeconds(key));
    }

    private long retryAfterSeconds(String key) {
        Long ttl = redis.getExpire(key, java.util.concurrent.TimeUnit.SECONDS);
        if (ttl == null || ttl < 0) {
            return window.toSeconds();
        }
        // At least one second: a zero Retry-After invites an immediate retry storm.
        return Math.max(ttl, 1L);
    }
}
