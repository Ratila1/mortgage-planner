package dev.nosurprise.auth.client;

import dev.nosurprise.auth.client.dto.CredentialsRequest;
import dev.nosurprise.auth.client.dto.IdentityDto;
import dev.nosurprise.auth.client.dto.LocalUserDto;
import dev.nosurprise.auth.client.dto.LocalUserRequest;
import dev.nosurprise.auth.client.dto.OAuthUserRequest;
import dev.nosurprise.auth.service.InvalidCredentialsException;
import dev.nosurprise.auth.service.VerifyTokenInvalidException;
import dev.nosurprise.common.problem.DependencyUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Internal User API client. Short timeouts plus retries and a circuit breaker keep Auth fail-closed:
 * when User is unavailable the caller gets 503 and no token is issued from incomplete data.
 * The raw password crosses only this internal contour and is never stored by Auth.
 */
@Component
public class UserClient {

    private static final Logger log = LoggerFactory.getLogger(UserClient.class);
    private static final Duration BLOCK_TIMEOUT = Duration.ofSeconds(5);

    private final WebClient webClient;
    private final CircuitBreaker circuitBreaker;
    private final int retries;

    public UserClient(WebClient userWebClient, CircuitBreaker userClientCircuitBreaker,
                      dev.nosurprise.auth.config.UserClientProperties properties) {
        this.webClient = userWebClient;
        this.circuitBreaker = userClientCircuitBreaker;
        this.retries = properties.retry();
    }

    public LocalUserDto createLocal(String email, String rawPassword) {
        return call(() -> webClient.post()
                .uri("/internal/v1/users/local")
                .bodyValue(new LocalUserRequest(email, rawPassword))
                .retrieve()
                .bodyToMono(LocalUserDto.class)
                .block(BLOCK_TIMEOUT));
    }

    public IdentityDto verifyCredentials(String email, String rawPassword) {
        try {
            return call(() -> webClient.post()
                    .uri("/internal/v1/credentials/verify")
                    .bodyValue(new CredentialsRequest(email, rawPassword))
                    .retrieve()
                    .bodyToMono(IdentityDto.class)
                    .block(BLOCK_TIMEOUT));
        } catch (WebClientResponseException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                throw new InvalidCredentialsException();
            }
            throw new DependencyUnavailableException("credential verification failed: " + ex.getStatusCode());
        }
    }

    public IdentityDto provisionOAuth(String email, String provider, String providerId,
                                      boolean providerEmailVerified) {
        return call(() -> webClient.post()
                .uri("/internal/v1/users/oauth")
                .bodyValue(new OAuthUserRequest(email, provider, providerId, providerEmailVerified))
                .retrieve()
                .bodyToMono(IdentityDto.class)
                .block(BLOCK_TIMEOUT));
    }

    public Optional<IdentityDto> findByEmail(String email) {
        return optional(() -> webClient.get()
                .uri(uri -> uri.path("/internal/v1/users/by-email").queryParam("email", email).build())
                .retrieve()
                .bodyToMono(IdentityDto.class)
                .block(BLOCK_TIMEOUT));
    }

    public Optional<IdentityDto> findById(UUID userId) {
        return optional(() -> webClient.get()
                .uri("/internal/v1/users/{id}", userId)
                .retrieve()
                .bodyToMono(IdentityDto.class)
                .block(BLOCK_TIMEOUT));
    }

    public void markEmailVerified(UUID userId) {
        try {
            call(() -> {
                webClient.post()
                        .uri("/internal/v1/users/{id}/email-verified", userId)
                        .retrieve()
                        .toBodilessEntity()
                        .block(BLOCK_TIMEOUT);
                return Boolean.TRUE;
            });
        } catch (WebClientResponseException.NotFound ex) {
            // The account vanished between the identity lookup and the confirmation: the token is dead.
            throw new VerifyTokenInvalidException();
        } catch (WebClientResponseException ex) {
            throw new DependencyUnavailableException("user service responded with " + ex.getStatusCode());
        }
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

    /**
     * Retries connection errors and 5xx (2 retries with 100/200 ms backoff) behind a circuit breaker.
     * Any remaining failure becomes 503 DEPENDENCY_UNAVAILABLE.
     */
    private <T> T call(Supplier<T> request) {
        Supplier<T> decorated = CircuitBreaker.decorateSupplier(circuitBreaker, request);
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
