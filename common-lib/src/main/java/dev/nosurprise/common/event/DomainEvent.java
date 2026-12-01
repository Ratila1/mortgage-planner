package dev.nosurprise.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Маркер доменного события. Все события имеют {@code eventId} (ключ идемпотентности),
 * {@code occurredAt} (время возникновения, UTC) и {@code schemaVersion} (версия схемы payload).
 */
public interface DomainEvent {

    UUID eventId();

    Instant occurredAt();

    int schemaVersion();
}
