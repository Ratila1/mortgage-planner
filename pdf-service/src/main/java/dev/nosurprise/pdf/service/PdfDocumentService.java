package dev.nosurprise.pdf.service;

import dev.nosurprise.pdf.domain.PdfDocument;
import dev.nosurprise.pdf.repository.PdfDocumentRepository;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Сервис хранения и отдачи PDF-документов (§хранение pdf-service).
 * Файл сохраняется в MongoDB GridFS-бакете {@code pdfs}, метаданные — в коллекции
 * {@code pdf_documents} с уникальным индексом по eventId (идемпотентность).
 */
@Service
public class PdfDocumentService {

    public static final String GRIDFS_BUCKET = "pdfs";

    private final PdfDocumentRepository repository;
    private final GridFsTemplate gridFsTemplate;
    private final Clock clock;

    public PdfDocumentService(PdfDocumentRepository repository,
                              GridFsTemplate gridFsTemplate,
                              Clock clock) {
        this.repository = repository;
        this.gridFsTemplate = gridFsTemplate;
        this.clock = clock;
    }

    /**
     * Сохраняет сгенерированный PDF в GridFS и создаёт метаданные.
     * Идемпотентно: если документ с таким eventId уже существует, возвращает его
     * без создания нового файла (повторная доставка не даёт дубля).
     *
     * @return существующий или только что созданный метаданные документа
     */
    public PdfDocument save(String eventId, String ownerType, String ownerId, String template,
                            String fileName, byte[] pdfBytes) {
        if (repository.existsByEventId(eventId)) {
            return repository.findByEventId(eventId)
                    .orElseThrow(() -> new IllegalStateException("eventId exists but document not found: " + eventId));
        }

        String sha256 = sha256(pdfBytes);
        String documentId = UUID.randomUUID().toString();
        ObjectId fileId;
        try {
            fileId = gridFsTemplate.store(
                    new ByteArrayInputStream(pdfBytes), fileName, "application/pdf",
                    java.util.Map.of(
                            "eventId", eventId,
                            "ownerType", ownerType,
                            "ownerId", ownerId,
                            "template", template,
                            "fileName", fileName,
                            "contentType", "application/pdf",
                            "sizeBytes", (long) pdfBytes.length,
                            "sha256", sha256,
                            "createdAt", Instant.now(clock)));
        } catch (RuntimeException ex) {
            // Повторная доставка могла опередить проверку existsByEventId.
            PdfDocument existing = repository.findByEventId(eventId).orElse(null);
            if (existing != null) {
                return existing;
            }
            throw ex;
        }

        PdfDocument document = new PdfDocument(
                documentId,
                eventId,
                ownerType,
                ownerId,
                template,
                fileName,
                fileId.toHexString(),
                "application/pdf",
                pdfBytes.length,
                sha256,
                Instant.now(clock));
        try {
            return repository.save(document);
        } catch (DuplicateKeyException ex) {
            // Уникальный индекс eventId сработал на параллельной вставке.
            return repository.findByEventId(eventId)
                    .orElseThrow(() -> new IllegalStateException("eventId exists but document not found: " + eventId));
        }
    }

    /** Находит метаданные по pdfId (GridFS ObjectId в строке). */
    public PdfDocument findById(String pdfId) {
        return repository.findById(pdfId)
                .orElseThrow(() -> new PdfNotFoundException("pdf not found: " + pdfId));
    }

    /** Проверка идемпотентности: существует ли документ с таким eventId. */
    public boolean existsByEventId(String eventId) {
        return repository.existsByEventId(eventId);
    }

    /** Находит метаданные по eventId (для повторной публикации pdf.ready). */
    public PdfDocument findByEventId(String eventId) {
        return repository.findByEventId(eventId)
                .orElseThrow(() -> new PdfNotFoundException("pdf not found by eventId: " + eventId));
    }

    /** Список метаданных по ownerType + ownerId (с пагинацией). */
    public Page<PdfDocument> findByOwner(String ownerType, String ownerId, Pageable pageable) {
        return repository.findByOwnerTypeAndOwnerId(ownerType, ownerId, pageable);
    }

    /** Отдаёт GridFS-ресурс файла по pdfId. */
    public GridFsResource getResource(String pdfId) {
        PdfDocument document = findById(pdfId);
        com.mongodb.client.gridfs.model.GridFSFile file = gridFsTemplate.findOne(
                Query.query(Criteria.where("_id").is(new ObjectId(document.gridfsFileId()))));
        if (file == null) {
            throw new PdfNotFoundException("pdf file not found in GridFS: " + pdfId);
        }
        return gridFsTemplate.getResource(file);
    }

    private static String sha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (DigestInputStream dis = new DigestInputStream(
                    new ByteArrayInputStream(data), digest)) {
                byte[] buffer = new byte[8192];
                while (dis.read(buffer) != -1) {
                    // читаем весь поток для вычисления дайджеста
                }
            }
            byte[] hash = digest.digest();
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("failed to compute sha256", ex);
        }
    }
}
