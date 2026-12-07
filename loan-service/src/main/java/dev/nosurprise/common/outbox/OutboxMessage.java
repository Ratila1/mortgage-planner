package dev.nosurprise.common.outbox;

import java.time.Instant;
import java.util.UUID;

public interface OutboxMessage {

    UUID eventId();

    Instant occurredAt();
}
