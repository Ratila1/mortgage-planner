package dev.nosurprise.notification.web;

import dev.nosurprise.notification.domain.Notification;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String type,
        String title,
        Map<String, Object> payload,
        boolean read,
        Instant createdAt
) {
    public static NotificationResponse from(Notification notification) {
        Map<String, Object> payload = notification.getPayload();
        if (payload == null && notification.getBody() != null) {
            payload = Map.of("message", notification.getBody());
        }
        String type = notification.getType()
                .replace('.', '_')
                .toUpperCase(Locale.ROOT);
        return new NotificationResponse(
                notification.getId(),
                type,
                notification.getTitle(),
                payload,
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
