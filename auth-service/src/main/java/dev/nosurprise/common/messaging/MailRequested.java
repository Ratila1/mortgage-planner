package dev.nosurprise.common.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Событие mail.requested (§8): JSON-record с eventId (UUID) и occurredAt (Instant),
 * плюс данные письма. Публикуется в topic-exchange domain.events, consuming — mail.send.q.
 * <p>
 * schemaVersion обязателен: notification-service читает событие типом из common-lib
 * ({@code dev.nosurprise.common.event.MailRequested}), где это поле — часть контракта {@code DomainEvent}.
 * Без него конвертер падает на «Cannot map null into type int».
 */
public record MailRequested(UUID eventId, Instant occurredAt, int schemaVersion, String to, String subject, String body)
        implements dev.nosurprise.common.outbox.OutboxMessage {

    /** Версия схемы этого события. */
    public static final int SCHEMA_VERSION = 1;

    public MailRequested {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be > 0");
        }
    }
}
