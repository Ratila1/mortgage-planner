package dev.nosurprise.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Событие изменения ставки банковского предложения: публикуется mortgage-service
 * (admin обновил ставку). Consuming — mortgage-service (пересчёт сценариев) и
 * notification-service (письма пользователям).
 */
public record OfferRateChanged(
        UUID eventId,
        Instant occurredAt,
        int schemaVersion,
        UUID offerId,
        BigDecimal oldRate,
        BigDecimal newRate
) implements DomainEvent {

    public OfferRateChanged {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be > 0");
        }
    }

    /** Версия схемы этого события. */
    public static final int SCHEMA_VERSION = 1;
}
