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
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Сервис хранения и отдачи PDF-документов (§хранение pdf-service).
 * Файл сохраняется в MongoDB GridFS-бакете {@code pdfs}, метаданные — в коллекции
 * {@code pdf_documents} с уникальным индексом по eventId (идемпотентность).
 */
@Service
public class PdfDocumentService {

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
                            String fileName, byte[] pdfBytes, String dataRef) {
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
                    Map.of(
                            "eventId", eventId,
                            "ownerType", ownerType,
                            "ownerId", ownerId,
                            "template", template,
                            "fileName", fileName,
                            "contentType", "application/pdf",
                            "sizeBytes", (long) pdfBytes.length,
                            "sha256", sha256,
                            "dataRef", dataRef,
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
                dataRef,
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

    public PdfDocument findById(String pdfId) {
        return repository.findById(pdfId)
                .orElseThrow(() -> new PdfNotFoundException("pdf not found: " + pdfId));
    }

    public boolean existsByEventId(String eventId) {
        return repository.existsByEventId(eventId);
    }

    public PdfDocument findByEventId(String eventId) {
        return repository.findByEventId(eventId)
                .orElseThrow(() -> new PdfNotFoundException("pdf not found by eventId: " + eventId));
    }

    public Optional<PdfDocument> findLatestByOwnerAndDataRef(
            String ownerType, String ownerId, String dataRef) {
        Optional<PdfDocument> document =
                repository.findFirstByOwnerTypeAndOwnerIdAndDataRefOrderByCreatedAtDesc(
                        ownerType, ownerId, dataRef);
        if (document.isPresent() || !"scenario".equals(ownerType)) {
            return document;
        }
        return repository.findFirstByOwnerTypeAndOwnerIdAndFileNameOrderByCreatedAtDesc(
                ownerType, ownerId, "scenario-" + dataRef + ".pdf");
    }

    public Page<PdfDocument> findByOwner(String ownerType, String ownerId, Pageable pageable) {
        return repository.findByOwnerTypeAndOwnerId(ownerType, ownerId, pageable);
    }

    /** Отдаёт GridFS-ресурс файла по метаданным документа (без повторного поиска в БД). */
    public GridFsResource getResource(PdfDocument document) {
        ObjectId fileId;
        try {
            fileId = new ObjectId(document.gridfsFileId());
        } catch (IllegalArgumentException ex) {
            throw new PdfNotFoundException("invalid pdf id: " + document.id(), ex);
        }
        com.mongodb.client.gridfs.model.GridFSFile file = gridFsTemplate.findOne(
                Query.query(Criteria.where("_id").is(fileId)));
        if (file == null) {
            throw new PdfNotFoundException("pdf file not found in GridFS: " + document.id());
        }
        return gridFsTemplate.getResource(file);
    }

    private static String sha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(data);
            byte[] hash = digest.digest();
            return java.util.HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("failed to compute sha256", ex);
        }
    }
}
