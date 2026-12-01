package dev.nosurprise.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Событие запроса отправки письма: публикуется любым сервисом, consuming —
 * notification-service (очередь mail.send.q / mail.requested).
 */
public record MailRequested(
        UUID eventId,
        Instant occurredAt,
        int schemaVersion,
        String to,
        String subject,
        String body
) implements DomainEvent {

    public MailRequested {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be > 0");
        }
    }

    /** Версия схемы этого события. */
    public static final int SCHEMA_VERSION = 1;
}
