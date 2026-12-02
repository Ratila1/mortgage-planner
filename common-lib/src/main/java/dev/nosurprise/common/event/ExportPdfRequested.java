package dev.nosurprise.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Событие запроса генерации PDF (§11 плана): публикуется инициатором (mortgage/loan),
 * consuming — pdf-service. Поля содержат только идентификаторы и ссылку на шаблон,
 * персональных данных нет — pdf-service забирает данные расчёта по своим сервисам.
 */
public record ExportPdfRequested(
        UUID eventId,
        Instant occurredAt,
        int schemaVersion,
        UUID ownerId,
        String ownerType,          // "scenario" | "loan-contract" | ...
        String template,           // имя шаблона в ресурсах pdf-service
        String dataRef,            // ссылка на данные для генерации (scenarioId / calcId и т. п. )
        String fileName,
        UUID scenarioId,           // сценарий ипотеки, для которого генерируется PDF
        UUID calcId                 // расчёт, лежащий в основе сценария
) implements DomainEvent {

    public ExportPdfRequested {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be > 0");
        }
    }

    /** Версия схемы этого события. */
    public static final int SCHEMA_VERSION = 1;
}
