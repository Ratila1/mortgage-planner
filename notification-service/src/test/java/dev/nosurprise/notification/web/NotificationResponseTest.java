package dev.nosurprise.notification.web;

import dev.nosurprise.notification.domain.Notification;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationResponseTest {

    @Test
    void mapsLegacyNotificationToFrontendShape() {
        Notification notification = new Notification(
                UUID.randomUUID(), UUID.randomUUID().toString(), "scenario.recalculated",
                "Сценарий пересчитан", "Ставка изменилась", "/scenarios/1");
        notification.setId(UUID.randomUUID());
        notification.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));

        NotificationResponse response = NotificationResponse.from(notification);

        assertThat(response.type()).isEqualTo("SCENARIO_RECALCULATED");
        assertThat(response.payload()).isEqualTo(Map.of("message", "Ставка изменилась"));
        assertThat(response.createdAt()).isEqualTo(notification.getCreatedAt());
    }

    @Test
    void preservesStructuredPayload() {
        Notification notification = new Notification(
                UUID.randomUUID(), UUID.randomUUID().toString(), "PDF_READY",
                "PDF готов", "Готов к скачиванию", "/scenarios/1");
        Map<String, Object> payload = Map.of("scenarioId", "scenario-1", "fileName", "scenario.pdf");
        notification.setPayload(payload);

        assertThat(NotificationResponse.from(notification).payload()).isEqualTo(payload);
    }
}
