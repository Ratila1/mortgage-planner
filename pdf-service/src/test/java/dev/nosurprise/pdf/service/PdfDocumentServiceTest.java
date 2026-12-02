package dev.nosurprise.pdf.service;

import dev.nosurprise.pdf.domain.PdfDocument;
import dev.nosurprise.pdf.repository.PdfDocumentRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-тест PdfDocumentService с моками репозитория и GridFsTemplate.
 */
@ExtendWith(MockitoExtension.class)
class PdfDocumentServiceTest {

    @Mock
    PdfDocumentRepository repository;

    @Mock
    GridFsTemplate gridFs;

    @Test
    @DisplayName("сохраняет документ и возвращает его с присвоенным id")
    void saveReturnsDocument() {
        PdfDocumentService service = new PdfDocumentService(repository, gridFs,
                java.time.Clock.systemUTC());

        when(repository.existsByEventId("evt-1")).thenReturn(false);
        when(gridFs.store(any(), eq("file.pdf"), eq("application/pdf"), any(Map.class)))
                .thenReturn(new ObjectId());
        when(repository.save(any(PdfDocument.class)))
                .thenAnswer(inv -> {
                    PdfDocument d = inv.getArgument(0);
                    return new PdfDocument("doc-1", d.eventId(), d.ownerType(), d.ownerId(),
                            d.dataRef(), d.template(), d.fileName(), d.gridfsFileId(), d.contentType(),
                            d.sizeBytes(), d.sha256(), d.createdAt());
                });

        PdfDocument saved = service.save("evt-1", "scenario", "owner-1", "mortgage-scenario",
                "file.pdf", new byte[]{1, 2, 3}, "calc-123");

        assertThat(saved.id()).isEqualTo("doc-1");
        assertThat(saved.eventId()).isEqualTo("evt-1");
        assertThat(saved.dataRef()).isEqualTo("calc-123");
        assertThat(saved.sizeBytes()).isEqualTo(3);
        assertThat(saved.sha256()).isNotEmpty();
        verify(repository).save(any(PdfDocument.class));
        verify(gridFs).store(any(), eq("file.pdf"), eq("application/pdf"), any(Map.class));
    }

    @Test
    @DisplayName("повторное сохранение с тем же eventId возвращает существующий документ (идемпотентность)")
    void saveIsIdempotentByEventId() {
        PdfDocumentService service = new PdfDocumentService(repository, gridFs,
                java.time.Clock.systemUTC());

        PdfDocument existing = new PdfDocument("doc-1", "evt-1", "scenario", "owner-1",
                "scenario-1", "t", "file.pdf", "gridfs-1", "application/pdf", 3, "sha", Instant.now());
        when(repository.existsByEventId("evt-1")).thenReturn(true);
        when(repository.findByEventId("evt-1")).thenReturn(Optional.of(existing));

        PdfDocument saved = service.save("evt-1", "scenario", "owner-1", "t", "file.pdf", new byte[]{1, 2, 3}, "calc-123");

        assertThat(saved).isEqualTo(existing);
        verify(repository).findByEventId("evt-1");
    }

    @Test
    @DisplayName("findById выбрасывает PdfNotFoundException если документа нет")
    void findByIdNotFound() {
        PdfDocumentService service = new PdfDocumentService(repository, gridFs,
                java.time.Clock.systemUTC());

        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById("missing"))
                .isInstanceOf(PdfNotFoundException.class);
    }

    @Test
    @DisplayName("findByOwner возвращает список документов владельца")
    void findByOwner() {
        PdfDocumentService service = new PdfDocumentService(repository, gridFs,
                java.time.Clock.systemUTC());

        PdfDocument doc = new PdfDocument("doc-1", "evt-1", "scenario", "owner-1",
                "scenario-1", "t", "file.pdf", "gridfs-1", "application/pdf", 3, "sha", Instant.now());
        when(repository.findByOwnerTypeAndOwnerId("scenario", "owner-1", org.springframework.data.domain.PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(doc)));

        Page<PdfDocument> result = service.findByOwner("scenario", "owner-1", org.springframework.data.domain.PageRequest.of(0, 20));

        assertThat(result.getContent()).hasSize(1).containsExactly(doc);
    }

    @Test
    @DisplayName("finds the latest PDF for a specific scenario and owner")
    void findLatestByOwnerAndDataRef() {
        PdfDocumentService service = new PdfDocumentService(repository, gridFs,
                java.time.Clock.systemUTC());
        PdfDocument doc = new PdfDocument("doc-1", "evt-1", "scenario", "owner-1",
                "scenario-1", "t", "file.pdf", "gridfs-1", "application/pdf",
                3, "sha", Instant.now());
        when(repository.findFirstByOwnerTypeAndOwnerIdAndDataRefOrderByCreatedAtDesc(
                "scenario", "owner-1", "scenario-1")).thenReturn(Optional.of(doc));

        assertThat(service.findLatestByOwnerAndDataRef("scenario", "owner-1", "scenario-1"))
                .contains(doc);
    }

    @Test
    @DisplayName("finds legacy scenario PDFs by filename")
    void findLegacyScenarioPdfByFileName() {
        PdfDocumentService service = new PdfDocumentService(repository, gridFs,
                java.time.Clock.systemUTC());
        PdfDocument doc = new PdfDocument("doc-1", "evt-1", "scenario", "owner-1",
                null, "scenario-1", "scenario-scenario-1.pdf", "gridfs-1",
                "application/pdf", 3, "sha", Instant.now());
        when(repository.findFirstByOwnerTypeAndOwnerIdAndDataRefOrderByCreatedAtDesc(
                "scenario", "owner-1", "scenario-1")).thenReturn(Optional.empty());
        when(repository.findFirstByOwnerTypeAndOwnerIdAndFileNameOrderByCreatedAtDesc(
                "scenario", "owner-1", "scenario-scenario-1.pdf")).thenReturn(Optional.of(doc));

        assertThat(service.findLatestByOwnerAndDataRef("scenario", "owner-1", "scenario-1"))
                .contains(doc);
    }
}
