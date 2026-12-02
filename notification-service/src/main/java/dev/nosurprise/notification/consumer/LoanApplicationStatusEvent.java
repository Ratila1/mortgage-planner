package dev.nosurprise.notification.consumer;

import java.time.Instant;
import java.util.UUID;

public record LoanApplicationStatusEvent(
        UUID eventId,
        Instant occurredAt,
        UUID applicationId,
        UUID userId,
        String status
) {
}
