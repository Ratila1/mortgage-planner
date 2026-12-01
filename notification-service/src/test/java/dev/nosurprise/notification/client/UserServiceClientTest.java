package dev.nosurprise.notification.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit-тест UserServiceClient: успешный ответ, отсутствие email, сбой downstream
 * (не глотает исключение молча — логирует и возвращает Optional.empty).
 */
class UserServiceClientTest {

    @Test
    @DisplayName("возвращает email пользователя при успешном ответе")
    void getUserEmailSuccess() {
        RestClient restClient = mock(RestClient.class);
        RestClient.RequestSpec requestSpec = mock(RestClient.RequestSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        when(restClient.get()).thenReturn(requestSpec);
        when(requestSpec.uri(anyString(), any(UUID.class))).thenReturn(requestSpec);
        when(requestSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(Map.class)).thenReturn(Map.of("email", "user@example.com"));

        UserServiceClient client = new TestClient(restClient);
        Optional<String> email = client.getUserEmail(UUID.randomUUID());

        assertThat(email).hasValue("user@example.com");
    }

    @Test
    @DisplayName("возвращает Optional.empty если email отсутствует в теле")
    void getUserEmailNoEmailField() {
        RestClient restClient = mock(RestClient.class);
        RestClient.RequestSpec requestSpec = mock(RestClient.RequestSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        when(restClient.get()).thenReturn(requestSpec);
        when(requestSpec.uri(anyString(), any(UUID.class))).thenReturn(requestSpec);
        when(requestSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(Map.class)).thenReturn(Map.of());

        UserServiceClient client = new TestClient(restClient);
        Optional<String> email = client.getUserEmail(UUID.randomUUID());

        assertThat(email).isEmpty();
    }

    @Test
    @DisplayName("при сбое downstream возвращает Optional.empty, не бросая исключение наружу")
    void getUserEmailDownstreamFailure() {
        RestClient restClient = mock(RestClient.class);
        RestClient.RequestSpec requestSpec = mock(RestClient.RequestSpec.class);

        when(restClient.get()).thenReturn(requestSpec);
        when(requestSpec.uri(anyString(), any(UUID.class))).thenReturn(requestSpec);
        when(requestSpec.retrieve())
                .thenThrow(new RuntimeException("connection refused"));

        UserServiceClient client = new TestClient(restClient);
        Optional<String> email = client.getUserEmail(UUID.randomUUID());

        assertThat(email).isEmpty();
    }

    private static class TestClient extends UserServiceClient {
        TestClient(RestClient restClient) {
            super(restClient, Duration.ofSeconds(5), "test-token");
        }
    }
}
