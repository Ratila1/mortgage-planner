package dev.nosurprise.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Событие пересчёта сценария ипотеки: публикуется mortgage-service после
 * пересчёта сценариев при смене ставки оффера. Consuming — notification-service
 * (запись уведомления + письмо).
 */
public record ScenarioRecalculated(
        UUID eventId,
        Instant occurredAt,
        int schemaVersion,
        UUID scenarioId,
        String calcId,
        UUID userId,
        BigDecimal oldRate,
        BigDecimal newRate,
        BigDecimal oldMonthlyPayment,
        BigDecimal newMonthlyPayment,
        BigDecimal oldOverpayment,
        BigDecimal newOverpayment
) implements DomainEvent {

    public ScenarioRecalculated {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be > 0");
        }
    }

    /** Версия схемы этого события. */
    public static final int SCHEMA_VERSION = 1;
}
