package dev.nosurprise.notification.consumer;

import dev.nosurprise.common.event.MailRequested;
import dev.nosurprise.notification.service.MailService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Unit-тест MailRequestedConsumer.
 */
@ExtendWith(MockitoExtension.class)
class MailRequestedConsumerTest {

    @Mock
    MailService mailService;

    @Mock
    StringRedisTemplate redis;

    @Mock
    ValueOperations<String, String> valueOps;

    @Test
    @DisplayName("отправляет письмо и помечает eventId как обработанный")
    void sendAndMarkDone() {
        when(redis.opsForValue()).thenReturn(valueOps);

        MailRequestedConsumer consumer = new MailRequestedConsumer(mailService, redis);

        MailRequested event = new MailRequested(
                UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION,
                "test@example.com", "Subject", "Body");

        when(valueOps.get(anyString())).thenReturn(null);
        when(valueOps.setIfAbsent(anyString(), eq("claimed"), any(Duration.class))).thenReturn(true);

        consumer.on(event);

        verify(mailService).send(event);
        verify(valueOps).set(eq("mail:requested:" + event.eventId()), eq("done"), any(Duration.class));
    }

    @Test
    @DisplayName("пропускает уже обработанное событие")
    void skipAlreadyDone() {
        when(redis.opsForValue()).thenReturn(valueOps);

        MailRequestedConsumer consumer = new MailRequestedConsumer(mailService, redis);

        MailRequested event = new MailRequested(
                UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION,
                "test@example.com", "Subject", "Body");

        when(valueOps.get(anyString())).thenReturn("done");

        consumer.on(event);

        verify(mailService, never()).send(any());
        verify(valueOps, never()).setIfAbsent(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("пропускает событие, если другой процесс уже обрабатывает")
    void skipBeingProcessed() {
        when(redis.opsForValue()).thenReturn(valueOps);

        MailRequestedConsumer consumer = new MailRequestedConsumer(mailService, redis);

        MailRequested event = new MailRequested(
                UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION,
                "test@example.com", "Subject", "Body");

        when(valueOps.get(anyString())).thenReturn(null);
        when(valueOps.setIfAbsent(anyString(), eq("claimed"), any(Duration.class))).thenReturn(false);

        consumer.on(event);

        verify(mailService, never()).send(any());
    }

    @Test
    @DisplayName("игнорирует невалидное событие")
    void invalidEventIgnored() {
        MailService mailServiceMock = mock(MailService.class);
        MailRequestedConsumer consumer = new MailRequestedConsumer(mailServiceMock, mock(StringRedisTemplate.class));

        assertThatThrownBy(() -> consumer.on(new MailRequested(null, Instant.now(), MailRequested.SCHEMA_VERSION, "a@b.c", "S", "B")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.on(new MailRequested(UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION, null, "S", "B")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.on(new MailRequested(UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION, "a@b.c", null, "B")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.on(new MailRequested(UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION, "a@b.c", "S", null)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(mailServiceMock, never()).send(any());
    }
}