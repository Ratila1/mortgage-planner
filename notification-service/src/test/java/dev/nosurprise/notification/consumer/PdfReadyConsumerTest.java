package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.PdfReady;
import dev.nosurprise.notification.client.UserServiceClient;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.service.MailService;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PdfReadyConsumerTest {

    @Mock NotificationService notificationService;
    @Mock MailService mailService;
    @Mock UserServiceClient userServiceClient;
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> valueOperations;

    @Test
    void createsNotificationWithDownloadPayload() {
        when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(valueOperations.setIfAbsent(anyString(), eq("claimed"), any(Duration.class))).thenReturn(true);
        when(userServiceClient.getUserEmail(any(UUID.class))).thenReturn(Optional.empty());

        UUID eventId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        UUID pdfId = UUID.randomUUID();
        PdfReady event = new PdfReady(
                eventId, Instant.now(), PdfReady.SCHEMA_VERSION, pdfId, "scenario", ownerId,
                "scenario", "scenario.pdf", 100, "hash", "application/pdf", scenarioId, UUID.randomUUID());

        new PdfReadyConsumer(notificationService, mailService, userServiceClient, redis).on(event);

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).createIfAbsent(notificationCaptor.capture());
        Notification notification = notificationCaptor.getValue();
        assertThat(notification.getType()).isEqualTo("PDF_READY");
        assertThat(notification.getPayload())
                .containsEntry("scenarioId", scenarioId.toString())
                .containsEntry("fileId", pdfId.toString())
                .containsEntry("fileName", "scenario.pdf");
    }
}
