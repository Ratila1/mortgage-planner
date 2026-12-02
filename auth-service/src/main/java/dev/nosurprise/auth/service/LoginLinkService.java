package dev.nosurprise.auth.service;

import dev.nosurprise.auth.client.UserClient;
import dev.nosurprise.auth.client.dto.IdentityDto;
import dev.nosurprise.auth.ratelimit.LoginLinkRateProperties;
import dev.nosurprise.common.messaging.MailRequested;
import dev.nosurprise.common.messaging.RabbitEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Magic link login instead of a one-time code: POST /api/auth/login-link sends a link,
 * POST /api/auth/login-link/consume exchanges its token for a session.
 * The token is 32 random bytes; Redis stores only its SHA-256 (loginlink:{hash} → userId, 10 min).
 * The link is single-use: consume deletes the key right after a successful read. A per-email limit
 * of 3 requests per 10 minutes prevents letter bombing; the answer is the same for unknown emails.
 */
@Service
public class LoginLinkService {

    static final String LINK_KEY_PREFIX = "loginlink:";
    static final String LINK_RATE_KEY_PREFIX = "loginlink:rate:";
    static final Duration LINK_TTL = Duration.ofMinutes(10);
    static final int TOKEN_BYTES = 32;

    private static final RedisScript<Long> INCR_EXPIRE = RedisScript.of(
            """
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """,
            Long.class);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserClient userClient;
    private final SessionIssuer sessionIssuer;
    private final RabbitEventPublisher publisher;
    private final StringRedisTemplate redis;
    private final LoginLinkRateProperties rateProperties;
    private final Clock clock;
    private final String baseUrl;

    public LoginLinkService(UserClient userClient, SessionIssuer sessionIssuer, RabbitEventPublisher publisher,
                            StringRedisTemplate redis, LoginLinkRateProperties rateProperties, Clock clock,
                            @Value("${app.base-url}") String baseUrl) {
        this.userClient = userClient;
        this.sessionIssuer = sessionIssuer;
        this.publisher = publisher;
        this.redis = redis;
        this.rateProperties = rateProperties;
        this.clock = clock;
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    public void requestLoginLink(String email) {
        String normalized = normalize(email);
        checkRateLimit(normalized);
        // A letter goes only to a registered address; the response does not reveal which one.
        Optional<IdentityDto> user = userClient.findByEmail(normalized);
        if (user.isEmpty()) {
            return;
        }
        String token = newToken();
        redis.opsForValue().set(LINK_KEY_PREFIX + sha256(token), user.get().id().toString(), LINK_TTL);
        String loginUrl = baseUrl + "/login?token=" + token;
        try {
            publisher.publish("mail.requested", new MailRequested(UUID.randomUUID(), clock.instant(), MailRequested.SCHEMA_VERSION, normalized,
                    "Ссылка для входа", "Войдите по ссылке: " + loginUrl
                    + " . Ссылка действительна 10 минут и работает один раз."));
        } catch (RuntimeException ex) {
            // The user can request the link again; the token stays valid for 10 minutes.
            redis.delete(LINK_KEY_PREFIX + sha256(token));
            throw ex;
        }
    }

    public LoginResult consumeLoginLink(String token, String issuedIp) {
        String hash = sha256(token == null ? "" : token);
        String stored = redis.opsForValue().get(LINK_KEY_PREFIX + hash);
        if (stored == null) {
            throw new OtpInvalidException("invalid login link");
        }
        // Single use: the key is deleted right after a successful read, before the session is issued.
        redis.delete(LINK_KEY_PREFIX + hash);
        IdentityDto identity = userClient.findById(UUID.fromString(stored))
                .orElseThrow(() -> new OtpInvalidException("invalid login link"));
        if (!identity.emailVerified()) {
            throw new EmailNotVerifiedException();
        }
        if (identity.blocked()) {
            throw new UserBlockedException();
        }
        return sessionIssuer.issue(identity, issuedIp);
    }

    private void checkRateLimit(String email) {
        String key = LINK_RATE_KEY_PREFIX + email;
        Long count = redis.execute(INCR_EXPIRE, List.of(key),
                Long.toString(rateProperties.window().toSeconds()));
        if (count == null) {
            throw new IllegalStateException("redis INCR returned null for " + key);
        }
        if (count > rateProperties.perEmail()) {
            throw new OtpRateLimitExceededException("too many login link requests");
        }
    }

    private static String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "http://localhost:8080";
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
