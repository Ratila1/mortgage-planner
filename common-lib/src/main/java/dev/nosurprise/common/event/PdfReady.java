package dev.nosurprise.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Событие завершения генерации PDF: публикуется pdf-service после сохранения файла
 * в Mongo GridFS. Инициатор забирает файл по {@code pdfId} через внутренний эндпоинт.
 */
public record PdfReady(
        UUID eventId,
        Instant occurredAt,
        int schemaVersion,
        UUID pdfId,
        String ownerType,
        UUID ownerId,
        String template,
        String fileName,
        long sizeBytes,
        String sha256,
        String contentType,
        UUID scenarioId,
        UUID calcId
) implements DomainEvent {

    public PdfReady {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be > 0");
        }
    }

    /** Версия схемы этого события. */
    public static final int SCHEMA_VERSION = 1;
}
