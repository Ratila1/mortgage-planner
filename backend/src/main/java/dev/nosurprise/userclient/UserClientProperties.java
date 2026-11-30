package dev.nosurprise.userclient;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Internal User API client settings: short timeouts, retries, a circuit breaker and a longer KYC timeout. */
@ConfigurationProperties(prefix = "app.user-client")
public record UserClientProperties(
        String baseUrl,
        String serviceToken,
        String callerService,
        Duration connectTimeout,
        Duration responseTimeout,
        Duration kycTimeout,
        int maxInMemorySizeBytes,
        int retry,
        CircuitBreakerSettings circuitBreaker) {

    public UserClientProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8082";
        }
        if (serviceToken == null) {
            serviceToken = "";
        }
        if (callerService == null || callerService.isBlank()) {
            callerService = "core";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofMillis(500);
        }
        if (responseTimeout == null) {
            responseTimeout = Duration.ofSeconds(2);
        }
        if (kycTimeout == null) {
            kycTimeout = Duration.ofSeconds(10);
        }
        if (maxInMemorySizeBytes < 6 * 1024 * 1024) {
            maxInMemorySizeBytes = 6 * 1024 * 1024;
        }
        if (retry < 0) {
            retry = 0;
        }
        if (circuitBreaker == null) {
            circuitBreaker = new CircuitBreakerSettings(50, 20, Duration.ofSeconds(10), 3);
        }
    }

    public record CircuitBreakerSettings(int failureRateThreshold, int slidingWindowSize,
                                         Duration waitDurationInOpenState,
                                         int permittedNumberOfCallsInHalfOpenState) {
        public CircuitBreakerSettings {
            if (failureRateThreshold <= 0) {
                failureRateThreshold = 50;
            }
            if (slidingWindowSize <= 0) {
                slidingWindowSize = 20;
            }
            if (waitDurationInOpenState == null) {
                waitDurationInOpenState = Duration.ofSeconds(10);
            }
            if (permittedNumberOfCallsInHalfOpenState <= 0) {
                permittedNumberOfCallsInHalfOpenState = 3;
            }
        }
    }
}
