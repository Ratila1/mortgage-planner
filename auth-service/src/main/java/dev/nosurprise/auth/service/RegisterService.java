package dev.nosurprise.auth.service;

import dev.nosurprise.auth.client.UserClient;
import dev.nosurprise.auth.client.dto.IdentityDto;
import dev.nosurprise.auth.client.dto.LocalUserDto;
import dev.nosurprise.auth.web.dto.RegisterRequest;
import dev.nosurprise.common.messaging.MailRequested;
import dev.nosurprise.common.messaging.RabbitEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Registration: User creates the account (bcrypt runs there even for an existing email), Auth
 * keeps the verification token in Redis and publishes mail.requested. There is no distributed
 * transaction: idempotency comes from the unique email and a repeated resend. An existing email
 * produces the same 202 response and no letter.
 */
@Service
public class RegisterService {

    private static final Logger log = LoggerFactory.getLogger(RegisterService.class);

    private final UserClient userClient;
    private final VerificationTokenStore tokenStore;
    private final RabbitEventPublisher publisher;
    private final Clock clock;
    private final String baseUrl;

    public RegisterService(UserClient userClient, VerificationTokenStore tokenStore,
                           RabbitEventPublisher publisher, Clock clock,
                           @Value("${app.base-url}") String baseUrl) {
        this.userClient = userClient;
        this.tokenStore = tokenStore;
        this.publisher = publisher;
        this.clock = clock;
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    public void register(RegisterRequest request) {
        String email = normalize(request.email());
        LocalUserDto result = userClient.createLocal(email, request.password());
        if (!result.created()) {
            return;
        }
        String token = tokenStore.create(result.identity().id());
        sendVerification(email, token);
    }

    public void resendVerification(String email) {
        String normalized = normalize(email);
        Optional<IdentityDto> user = userClient.findByEmail(normalized);
        if (user.isEmpty() || user.get().emailVerified()) {
            return;
        }
        String token = tokenStore.create(user.get().id());
        sendVerification(normalized, token);
    }

    private void sendVerification(String email, String token) {
        String confirmUrl = baseUrl + "/verify-email?token=" + token;
        try {
            publisher.publish("mail.requested", new MailRequested(UUID.randomUUID(), clock.instant(), MailRequested.SCHEMA_VERSION, email,
                    "Confirm your email",
                    "Confirm your email: " + confirmUrl + " . The link is valid for 24 hours."));
        } catch (RuntimeException ex) {
            // Registration stays successful: the letter can be requested again.
            log.warn("verification mail was not published for {}: {}", email, ex.getMessage());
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
