package dev.nosurprise.notification.client;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Клиент user-service для получения получателей рассылок (§12 плана).
 * Эндпоинт: GET /api/internal/users?status=active&emailVerified=true&page=&size=
 * Заголовок: X-Service-Token для сервис-ту-сервис аутентификации.
 */
@Component
public class UserServiceClient {

    private final RestClient restClient;

    public UserServiceClient(@org.springframework.beans.factory.annotation.Value("${app.notification.user-service.base-url}") String baseUrl,
                             @org.springframework.beans.factory.annotation.Value("${app.notification.user-service.timeout:5s}") Duration timeout,
                             @org.springframework.beans.factory.annotation.Value("${app.notification.service-token}") String serviceToken) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Content-Type", "application/json")
                .defaultHeader("X-Service-Token", serviceToken)
                .requestFactory(factory)
                .build();
    }

    /**
     * Страница активных пользователей с подтверждённым email.
     * @return карта с полями content (List<UserDto>), totalElements, totalPages, number, size
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getActiveVerifiedUsers(int page, int size) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/internal/users")
                        .queryParam("status", "active")
                        .queryParam("emailVerified", "true")
                        .queryParam("page", page)
                        .queryParam("size", size)
                        .build())
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<Map<String, Object>>() {});
    }

    /** DTO пользователя для внутреннего API. */
    public record UserDto(UUID id, String email, String status, boolean emailVerified) {}
}