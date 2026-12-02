package dev.nosurprise.pdf.web;

import dev.nosurprise.pdf.domain.PdfDocument;
import dev.nosurprise.pdf.service.PdfDocumentService;
import org.springframework.core.io.Resource;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


/**
 * Внутренний REST API pdf-service для сервисов-заказчиков (доступ по X-Service-Token,
 * см. SecurityConfig). Контекст /pdf → полные пути:
 *   GET /pdf/api/internal/documents/{pdfId} — отдать файл
 *   GET /pdf/api/internal/documents/scenario/{scenarioId}?ownerId=... — id PDF сценария
 *   GET /pdf/api/internal/documents?ownerType=&ownerId= — список метаданных
 */
@RestController
@RequestMapping("/api/internal/documents")
public class PdfDocumentController {

    private final PdfDocumentService documentService;

    public PdfDocumentController(PdfDocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/scenario/{scenarioId}")
    public List<String> findScenarioPdfIds(
            @PathVariable String scenarioId,
            @RequestParam String ownerId) {
        return documentService.findLatestByOwnerAndDataRef("scenario", ownerId, scenarioId)
                .map(document -> List.of(document.id()))
                .orElseGet(List::of);
    }

    @GetMapping("/{pdfId}")
    public ResponseEntity<Resource> download(@PathVariable String pdfId) {
        PdfDocument document = documentService.findById(pdfId);
        GridFsResource resource = documentService.getResource(document);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(document.fileName(), java.nio.charset.StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(resource);
    }

    @GetMapping
    public Page<PdfDocument> list(
            @RequestParam(required = false) String ownerType,
            @RequestParam(required = false) String ownerId,
            @PageableDefault(size = 20) Pageable pageable) {
        if (ownerType != null && ownerId != null) {
            return documentService.findByOwner(ownerType, ownerId, pageable);
        }
        return Page.empty();
    }
}
