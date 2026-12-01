package dev.nosurprise.pdf.web;

import dev.nosurprise.pdf.domain.PdfDocument;
import dev.nosurprise.pdf.service.PdfDocumentService;
import org.springframework.core.io.Resource;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Внутренний REST API pdf-service для сервисов-заказчиков (доступ по X-Service-Token,
 * см. SecurityConfig). Контекст /pdf → полные пути:
 *   GET /pdf/api/internal/documents/{pdfId} — отдать файл
 *   GET /pdf/api/internal/documents?ownerType=&ownerId= — список метаданных
 */
@RestController
@RequestMapping("/api/internal/documents")
public class PdfDocumentController {

    private final PdfDocumentService documentService;

    public PdfDocumentController(PdfDocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/{pdfId}")
    public ResponseEntity<Resource> download(@PathVariable String pdfId) {
        GridFsResource resource = documentService.getResource(pdfId);
        PdfDocument document = documentService.findById(pdfId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + document.fileName() + "\"")
                .body(resource);
    }

    @GetMapping
    public List<PdfDocument> list(
            @RequestParam(required = false) String ownerType,
            @RequestParam(required = false) String ownerId) {
        if (ownerType != null && ownerId != null) {
            return documentService.findByOwner(ownerType, ownerId);
        }
        return List.of();
    }
}
