package dev.nosurprise.sms.telegram.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

/** Internal calls to core (former monolith), protected by the shared X-Service-Token. */
@Component
public class MainBackendClient {

    private static final Logger log = LoggerFactory.getLogger(MainBackendClient.class);

    private final RestClient restClient;

    /**
     * Timeouts are mandatory: without them a hung backend would hold the dispatch/Telegram thread
     * forever (RestClient waits indefinitely by default).
     */
    public MainBackendClient(@Value("${app.main-backend.base-url}") String baseUrl,
                             @Value("${app.main-backend.timeout:PT3S}") Duration timeout,
                             @Value("${app.service.token}") String serviceToken) {
        var httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader("X-Service-Token", serviceToken)
                .build();
    }

    public void completeVerification(UUID verificationId) {
        restClient.post()
                .uri("/api/internal/verifications/{id}/complete", verificationId)
                .retrieve()
                .onStatus(status -> status.value() >= 400, (request, response) -> {
                    throw new IllegalStateException(
                            "Backend rejected verification completion: HTTP " + response.getStatusCode().value());
                })
                .toBodilessEntity();
        log.debug("verification {} completed by core", verificationId);
    }
}
