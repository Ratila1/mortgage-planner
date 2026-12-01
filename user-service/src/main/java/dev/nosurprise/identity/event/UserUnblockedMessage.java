package dev.nosurprise.identity.event;

import dev.nosurprise.common.outbox.OutboxMessage;

import java.time.Instant;
import java.util.UUID;

/** Payload of user.unblocked. */
public record UserUnblockedMessage(UUID eventId, Instant occurredAt, UUID userId) implements OutboxMessage {
}
