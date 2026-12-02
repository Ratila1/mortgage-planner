package dev.nosurprise.pdf.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/**
 * Метаданные сохранённого PDF-файла в GridFS-бакете {@code pdfs}.
 * Хранит только метаданные: сам файл лежит в GridFS коллекциях fs.files / fs.chunks.
 * Поле {@code eventId} — ключ идемпотентности: уникальный индекс предотвращает
 * создание дубля при повторной доставке одного события export.pdf.requested.
 */
@Document(collection = "pdf_documents")
public record PdfDocument(
        @Id String id,
        /** Уникальный ключ идемпотентности (eventId из export.pdf.requested). */
        @Indexed(unique = true) String eventId,
        String ownerType,      // "scenario" | "loan-contract" | ...
        String ownerId,
        String dataRef,
        String template,
        String fileName,
        String gridfsFileId,   // ObjectId файла в GridFS бакете pdfs
        String contentType,
        long sizeBytes,
        String sha256,
        Instant createdAt
) {
}
