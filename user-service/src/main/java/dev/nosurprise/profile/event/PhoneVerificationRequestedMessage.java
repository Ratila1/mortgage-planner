package dev.nosurprise.profile.event;

import dev.nosurprise.common.outbox.OutboxMessage;

import java.time.Instant;
import java.util.UUID;

public record PhoneVerificationRequestedMessage(
        UUID eventId,
        Instant occurredAt,
        UUID verificationId,
        UUID userId,
        String operationType,
        String operationRef,
        UUID smsId,
        int ttlMinutes
) implements OutboxMessage {
}
