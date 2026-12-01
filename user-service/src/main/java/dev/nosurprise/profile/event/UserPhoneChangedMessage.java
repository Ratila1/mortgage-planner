package dev.nosurprise.profile.event;

import dev.nosurprise.common.outbox.OutboxMessage;

import java.time.Instant;
import java.util.UUID;

/** Payload of user.phone.changed; SMS/Telegram keeps its binding in sync with it. */
public record UserPhoneChangedMessage(UUID eventId, Instant occurredAt, UUID userId, String oldPhone,
                                      String newPhone) implements OutboxMessage {
}
