package dev.nosurprise.notification.consumer;

import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanApplicationNotificationConsumerTest {

    @Mock NotificationService notificationService;
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> valueOperations;

    @Test
    void persistsUserNotificationForApprovedApplication() {
        when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(valueOperations.setIfAbsent(anyString(), eq("claimed"), any(Duration.class))).thenReturn(true);

        UUID eventId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        var event = new LoanApplicationStatusEvent(eventId, Instant.now(), applicationId, userId, "APPROVED");

        new LoanApplicationNotificationConsumer(notificationService, redis).on(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).createIfAbsent(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo("LOAN_APPROVED");
        assertThat(captor.getValue().getPayload())
                .containsEntry("applicationId", applicationId.toString())
                .containsEntry("cardUrl", "/loans/" + applicationId);
    }

    @Test
    void persistsContractReadyNotificationWithDownloadUrl() {
        when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(valueOperations.setIfAbsent(anyString(), eq("claimed"), any(Duration.class))).thenReturn(true);

        UUID applicationId = UUID.randomUUID();
        var event = new LoanApplicationStatusEvent(UUID.randomUUID(), Instant.now(), applicationId,
                UUID.randomUUID(), "CONTRACT_READY");

        new LoanApplicationNotificationConsumer(notificationService, redis).on(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).createIfAbsent(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo("LOAN_CONTRACT_READY");
        assertThat(captor.getValue().getPayload())
                .containsEntry("applicationId", applicationId.toString())
                .containsEntry("contractUrl", "/api/loans/applications/" + applicationId + "/documents/contract");
    }
}
