package dev.nosurprise.auth.service;

import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis storage of refresh tokens: key refresh:{userId}:{sha256(token)} → JSON metadata, TTL 30 days.
 * The opaque token itself is never stored, only its SHA-256 inside the key name.
 */
@Component
public class RefreshTokenStore {

    static final String KEY_PREFIX = "refresh:";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final JwtProperties properties;

    public RefreshTokenStore(StringRedisTemplate redis, ObjectMapper objectMapper, JwtProperties properties) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void create(UUID userId, String token, RefreshMetadata metadata) {
        redis.opsForValue().set(key(userId, token), toJson(metadata), properties.refreshTtl());
    }

    /**
     * Atomically reads and deletes the key (GETDEL): two parallel /refresh calls with the same token
     * cannot both pass — the second one sees no key.
     */
    public Optional<RefreshMetadata> consume(UUID userId, String token) {
        String value = redis.execute((RedisCallback<String>) connection ->
                {
                    byte[] raw = connection.stringCommands()
                            .getDel(key(userId, token).getBytes(StandardCharsets.UTF_8));
                    return raw == null ? null : new String(raw, StandardCharsets.UTF_8);
                });
        return value == null ? Optional.empty() : parse(value);
    }

    public void delete(UUID userId, String token) {
        redis.delete(key(userId, token));
    }

    /** Removes all refresh tokens of the user (block, role change): "log in again everywhere". */
    public void deleteAll(UUID userId) {
        ScanOptions options = ScanOptions.scanOptions().match(KEY_PREFIX + userId + ":*").count(100).build();
        List<String> keys = new ArrayList<>();
        try (org.springframework.data.redis.core.Cursor<String> cursor = redis.scan(options)) {
            cursor.forEachRemaining(keys::add);
        }
        if (!keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    static String key(UUID userId, String token) {
        return KEY_PREFIX + userId + ":" + sha256Hex(token);
    }

    static String sha256Hex(String value) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String toJson(RefreshMetadata metadata) {
        return objectMapper.writeValueAsString(metadata);
    }

    private Optional<RefreshMetadata> parse(String value) {
        try {
            return Optional.of(objectMapper.readValue(value, RefreshMetadata.class));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
