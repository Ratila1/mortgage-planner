package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;
import dev.nosurprise.loan.config.InternalServiceTokenProvider;

public class UserClientImpl implements UserClient {

    private final RestClient rest;
    private final InternalServiceTokenProvider serviceTokenProvider;

    public UserClientImpl(RestClient.Builder builder, String baseUrl,
                          InternalServiceTokenProvider serviceTokenProvider) {
        this.rest = builder.baseUrl(baseUrl).build();
        this.serviceTokenProvider = serviceTokenProvider;
    }

    @Override
    public void assertNotBlocked(String userId) {
        StatusDto dto = rest.get()
                .uri("/internal/v1/users/{id}/status", userId)
                .header("X-Service-Token", serviceTokenProvider.token())
                .retrieve()
                .body(StatusDto.class);
        if (dto != null && dto.blocked()) {
            throw new dev.nosurprise.loan.client.UserBlockedException();
        }
    }

    /** DTO для ответа user-service GET /internal/v1/users/{id}/status. */
    public record StatusDto(boolean blocked, boolean emailVerified) {
    }
}
