package dev.nosurprise.userclient;

import dev.nosurprise.common.account.KycRequiredException;
import dev.nosurprise.common.account.ProfileIncompleteException;
import dev.nosurprise.common.account.UserBlockedException;
import dev.nosurprise.common.kyc.KycContent;
import dev.nosurprise.common.kyc.KycMetadata;
import dev.nosurprise.common.kyc.KycNotFoundException;
import dev.nosurprise.common.profile.ProfileData;
import dev.nosurprise.common.profile.ProfileView;
import dev.nosurprise.common.problem.DependencyUnavailableException;
import dev.nosurprise.userclient.dto.EmailDto;
import dev.nosurprise.userclient.dto.KycLatestDto;
import dev.nosurprise.userclient.dto.ProfileDto;
import dev.nosurprise.userclient.dto.PurgeKycRequest;
import dev.nosurprise.userclient.dto.StatusDto;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Internal User API client. Core never reads the user database directly: profile, KYC, blocked
 * status and email come from User over REST with X-Service-Token. Short timeouts, retries for
 * connection errors and 5xx, and a circuit breaker; any remaining failure is a fail-closed 503.
 * KYC content uses a separate client with a 10 s timeout and a 6 MB buffer.
 */
@Component
public class UserClient {

    private static final Logger log = LoggerFactory.getLogger(UserClient.class);
    private static final Duration BLOCK_TIMEOUT = Duration.ofSeconds(12);

    private final WebClient webClient;
    private final WebClient kycWebClient;
    private final CircuitBreaker circuitBreaker;
    private final int retries;

    public UserClient(@Qualifier("userWebClient") WebClient webClient,
                      @Qualifier("userKycWebClient") WebClient kycWebClient,
                      @org.springframework.beans.factory.annotation.Qualifier("userClientCircuitBreaker")
                      CircuitBreaker userClientCircuitBreaker, UserClientProperties properties) {
        this.webClient = webClient;
        this.kycWebClient = kycWebClient;
        this.circuitBreaker = userClientCircuitBreaker;
        this.retries = properties.retry();
    }

    /** 404 is treated as blocked: an unknown user must not act. */
    public void assertNotBlocked(UUID userId) {
        StatusDto status = optional(() -> webClient.get()
                .uri("/internal/v1/users/{id}/status", userId)
                .retrieve()
                .bodyToMono(StatusDto.class)
                .block(BLOCK_TIMEOUT)).orElseThrow(UserBlockedException::new);
        if (status.blocked()) {
            throw new UserBlockedException();
        }
    }

    public Optional<ProfileView> profile(UUID userId) {
        return optional(() -> webClient.get()
                .uri("/internal/v1/users/{id}/profile", userId)
                .retrieve()
                .bodyToMono(ProfileDto.class)
                .block(BLOCK_TIMEOUT)).map(dto -> dto.toView(userId));
    }

    public ProfileView requireProfile(UUID userId) {
        return profile(userId).orElseThrow(ProfileIncompleteException::new);
    }

    public ProfileView saveProfile(UUID userId, ProfileData profile) {
        ProfileDto saved = call(() -> webClient.put()
                .uri("/internal/v1/users/{id}/profile", userId)
                .bodyValue(profile)
                .retrieve()
                .bodyToMono(ProfileDto.class)
                .block(BLOCK_TIMEOUT));
        if (saved == null) {
            throw new DependencyUnavailableException("user service returned an empty profile");
        }
        return saved.toView(userId);
    }

    public Optional<KycMetadata> latestKyc(UUID userId) {
        return optional(() -> webClient.get()
                .uri("/internal/v1/users/{id}/kyc/latest", userId)
                .retrieve()
                .bodyToMono(KycLatestDto.class)
                .block(BLOCK_TIMEOUT)).map(KycLatestDto::toMetadata);
    }

    public KycMetadata requireUsablePassport(UUID userId) {
        return latestKyc(userId).filter(KycMetadata::contentAvailable)
                .orElseThrow(KycRequiredException::new);
    }

    public KycContent loadKyc(UUID userId, UUID documentId) {
        ResponseEntity<byte[]> response;
        try {
            response = callKyc(() -> kycWebClient.get()
                    .uri("/internal/v1/users/{id}/kyc/{documentId}", userId, documentId)
                    .retrieve()
                    .toEntity(byte[].class)
                    .block(BLOCK_TIMEOUT));
        } catch (WebClientResponseException.NotFound ex) {
            throw new KycNotFoundException();
        } catch (WebClientResponseException ex) {
            throw new DependencyUnavailableException("user service responded with " + ex.getStatusCode());
        }
        if (response == null || response.getBody() == null) {
            throw new KycNotFoundException();
        }
        String contentType = response.getHeaders().getFirst("X-Kyc-Content-Type");
        return new KycContent(response.getBody(), contentType == null ? "application/octet-stream" : contentType);
    }

    public Optional<EmailDto> email(UUID userId) {
        return optional(() -> webClient.get()
                .uri("/internal/v1/users/{id}/email", userId)
                .retrieve()
                .bodyToMono(EmailDto.class)
                .block(BLOCK_TIMEOUT));
    }

    public void purgeKyc(Collection<UUID> documentIds) {
        if (documentIds.isEmpty()) {
            return;
        }
        call(() -> {
            webClient.post()
                    .uri("/internal/v1/kyc/purge")
                    .bodyValue(new PurgeKycRequest(java.util.List.copyOf(documentIds)))
                    .retrieve()
                    .toBodilessEntity()
                    .block(BLOCK_TIMEOUT);
            return Boolean.TRUE;
        });
    }

    private <T> Optional<T> optional(Supplier<T> request) {
        try {
            return Optional.ofNullable(call(request));
        } catch (WebClientResponseException.NotFound ex) {
            return Optional.empty();
        } catch (WebClientResponseException ex) {
            throw new DependencyUnavailableException("user service responded with " + ex.getStatusCode());
        }
    }

    /** Retries connection errors and 5xx (2 retries, 100/200 ms backoff) behind a circuit breaker. */
    private <T> T call(Supplier<T> request) {
        return retrying(request, circuitBreaker);
    }

    private <T> T callKyc(Supplier<T> request) {
        return retrying(request, circuitBreaker);
    }

    private <T> T retrying(Supplier<T> request, CircuitBreaker breaker) {
        Supplier<T> decorated = CircuitBreaker.decorateSupplier(breaker, request);
        RuntimeException last = null;
        for (int attempt = 0; attempt <= retries; attempt++) {
            try {
                return decorated.get();
            } catch (CallNotPermittedException ex) {
                log.warn("user client circuit breaker is OPEN, failing fast");
                throw new DependencyUnavailableException("user service temporarily unavailable (circuit breaker open)");
            } catch (WebClientRequestException ex) {
                last = ex;
            } catch (WebClientResponseException ex) {
                if (ex.getStatusCode().is5xxServerError()) {
                    last = ex;
                } else {
                    throw ex;
                }
            } catch (WebClientException ex) {
                last = ex;
            }
            if (attempt < retries) {
                sleep(100L << attempt);
            }
        }
        log.error("user service is unavailable", last);
        throw new DependencyUnavailableException("user service is unavailable");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DependencyUnavailableException("user service call was interrupted");
        }
    }
}
