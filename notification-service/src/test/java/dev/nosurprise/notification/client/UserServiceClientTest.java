package dev.nosurprise.notification.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit-тест UserServiceClient: при сбое downstream возвращает Optional.empty,
 * не бросая исключение наружу (логирует предупреждение).
 */
class UserServiceClientTest {

    @Test
    @DisplayName("при сбое downstream возвращает Optional.empty, не бросая исключение наружу")
    void getUserEmailDownstreamFailure() {
        RestClient restClient = mock(RestClient.class);
        when(restClient.get()).thenThrow(new RuntimeException("connection refused"));

        UserServiceClient client = new UserServiceClient(restClient);
        Optional<String> email = client.getUserEmail(UUID.randomUUID());

        assertThat(email).isEmpty();
    }
}
