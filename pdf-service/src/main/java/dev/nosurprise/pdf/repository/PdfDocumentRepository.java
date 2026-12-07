package dev.nosurprise.pdf.repository;

import dev.nosurprise.pdf.domain.PdfDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * Репозиторий метаданных PDF (§хранение pdf-service).
 * Обеспечивает идемпотентность по eventId через уникальный индекс
 * (ранее объявленный в PdfDocumentIndexes).
 */
public interface PdfDocumentRepository extends MongoRepository<PdfDocument, String> {

    Optional<PdfDocument> findByEventId(String eventId);

    List<PdfDocument> findByOwnerTypeAndOwnerId(String ownerType, String ownerId);

    Page<PdfDocument> findByOwnerTypeAndOwnerId(String ownerType, String ownerId, Pageable pageable);

    boolean existsByEventId(String eventId);
}
