package dev.nosurprise.identity.event;

import dev.nosurprise.common.outbox.OutboxMessage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Payload of user.roles.changed; Auth invalidates the user's refresh tokens on it. */
public record UserRolesChangedMessage(UUID eventId, Instant occurredAt, UUID userId, List<String> roles)
        implements OutboxMessage {
}
