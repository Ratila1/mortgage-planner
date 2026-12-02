package dev.nosurprise.notification.client;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Клиент user-service для получения данных пользователей (§MICROLOANS.md).
 * Эндпоинт email: GET /internal/v1/users/{id}/email (X-Service-Token).
 */
@Component
public class UserServiceClient {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(UserServiceClient.class);

    private final RestClient restClient;

    @Autowired
    public UserServiceClient(@Value("${app.notification.user-service.base-url}") String baseUrl,
                             @Value("${app.notification.user-service.timeout:5s}") Duration timeout,
                             @Value("${app.notification.service-token}") String serviceToken) {
        this(buildRestClient(baseUrl, timeout, serviceToken));
    }

    UserServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    private static RestClient buildRestClient(String baseUrl, Duration timeout, String serviceToken) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());

        return RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Content-Type", "application/json")
                .defaultHeader("X-Service-Token", serviceToken)
                .requestFactory(factory)
                .build();
    }

    /**
     * Возвращает email пользователя по его id, если он найден.
     */
    @SuppressWarnings("unchecked")
    public Optional<String> getUserEmail(UUID userId) {
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/internal/v1/users/{id}/email", userId)
                    .retrieve()
                    .body(Map.class);
            if (body == null) {
                return Optional.empty();
            }
            Object email = body.get("email");
            return email == null ? Optional.empty() : Optional.of(email.toString());
        } catch (Exception ex) {
            log.warn("user-service call failed for user {}", userId, ex);
            return Optional.empty();
        }
    }
}