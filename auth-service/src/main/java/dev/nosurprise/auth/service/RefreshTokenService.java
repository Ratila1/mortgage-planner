package dev.nosurprise.auth.service;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.UUID;

/**
 * Refresh tokens: a random opaque token (not a JWT), only its SHA-256 is stored in Redis.
 * Rotation happens on every /refresh: the old key is consumed atomically and a new token is issued
 * with the same roles/emailVerified/provider snapshot. Cookie value: {userId}.{opaqueToken}.
 */
@Service
public class RefreshTokenService {

    static final String COOKIE_SEPARATOR = ".";
    static final int TOKEN_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenStore store;
    private final JwtProperties properties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenStore store, JwtProperties properties, Clock clock) {
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedRefreshToken issue(UUID userId, RefreshMetadata metadata) {
        String token = newToken();
        RefreshMetadata stored = new RefreshMetadata(clock.instant(), metadata.issuedIp(), metadata.roles(),
                metadata.emailVerified(), metadata.provider());
        store.create(userId, token, stored);
        return new IssuedRefreshToken(userId, token, cookieValue(userId, token),
                stored.createdAt().plus(properties.refreshTtl()));
    }

    /** Rotation: the old token is consumed (invalidated), the new one keeps the same snapshot. */
    public RotatedRefreshToken rotate(String cookieValue, String issuedIp) {
        ParsedCookie parsed = parse(cookieValue);
        RefreshMetadata metadata = store.consume(parsed.userId(), parsed.token())
                .orElseThrow(InvalidRefreshTokenException::new);
        RefreshMetadata withIp = new RefreshMetadata(metadata.createdAt(), issuedIp, metadata.roles(),
                metadata.emailVerified(), metadata.provider());
        IssuedRefreshToken issued = issue(parsed.userId(), withIp);
        return new RotatedRefreshToken(issued, metadata);
    }

    public UUID userIdFrom(String cookieValue) {
        return parse(cookieValue).userId();
    }

    /** Logout: removes the current refresh token. A missing/expired token is not an error. */
    public void revoke(String cookieValue) {
        ParsedCookie parsed = parse(cookieValue);
        store.delete(parsed.userId(), parsed.token());
    }

    public void revokeAll(UUID userId) {
        store.deleteAll(userId);
    }

    static String cookieValue(UUID userId, String token) {
        return userId + COOKIE_SEPARATOR + token;
    }

    private ParsedCookie parse(String cookieValue) {
        if (cookieValue == null) {
            throw new InvalidRefreshTokenException();
        }
        int separator = cookieValue.indexOf(COOKIE_SEPARATOR);
        if (separator <= 0 || separator == cookieValue.length() - 1) {
            throw new InvalidRefreshTokenException();
        }
        UUID userId;
        try {
            userId = UUID.fromString(cookieValue.substring(0, separator));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRefreshTokenException();
        }
        return new ParsedCookie(userId, cookieValue.substring(separator + 1));
    }

    private record ParsedCookie(UUID userId, String token) {
    }

    /** Newly issued token plus the snapshot it continues. */
    public record RotatedRefreshToken(IssuedRefreshToken issued, RefreshMetadata metadata) {
    }

    private static String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
