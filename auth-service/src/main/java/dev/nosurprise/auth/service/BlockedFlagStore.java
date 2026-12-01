package dev.nosurprise.auth.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Blocked flag in Redis: set by the user.blocked event, cleared by user.unblocked. /refresh checks
 * only this flag and does not call the User service. 30 days covers the refresh token TTL.
 */
@Component
public class BlockedFlagStore {

    static final String KEY_PREFIX = "auth:blocked:";
    static final Duration TTL = Duration.ofDays(30);

    private final StringRedisTemplate redis;

    public BlockedFlagStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void markBlocked(UUID userId) {
        redis.opsForValue().set(KEY_PREFIX + userId, "1", TTL);
    }

    public void clear(UUID userId) {
        redis.delete(KEY_PREFIX + userId);
    }

    public boolean isBlocked(UUID userId) {
        return Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + userId));
    }

    /** Consumer idempotency: SET NX auth:processed:{eventId}, TTL 7 days. */
    public boolean claimEvent(UUID eventId) {
        return Boolean.TRUE.equals(redis.opsForValue()
                .setIfAbsent("auth:processed:" + eventId, "1", Duration.ofDays(7)));
    }
}
