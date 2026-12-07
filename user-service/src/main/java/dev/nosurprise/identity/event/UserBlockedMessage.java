package dev.nosurprise.identity.event;

import dev.nosurprise.common.outbox.OutboxMessage;

import java.time.Instant;
import java.util.UUID;

/** Payload of user.blocked. */
public record UserBlockedMessage(UUID eventId, Instant occurredAt, UUID userId) implements OutboxMessage {
}
