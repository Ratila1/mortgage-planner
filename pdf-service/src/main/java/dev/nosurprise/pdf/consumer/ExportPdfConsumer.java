package dev.nosurprise.pdf.consumer;

import dev.nosurprise.common.event.ExportPdfRequested;
import dev.nosurprise.common.event.PdfReady;
import dev.nosurprise.pdf.client.ScenarioExportClient;
import dev.nosurprise.pdf.client.ScenarioExportData;
import dev.nosurprise.pdf.config.RabbitConfig;
import dev.nosurprise.pdf.generator.PdfGenerator;
import dev.nosurprise.pdf.publisher.PdfReadyPublisher;
import dev.nosurprise.pdf.service.PdfDocumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Consumer очереди export.pdf.q (§генерация pdf-service).
 * Обрабатывает событие export.pdf.requested: генерирует PDF через OpenPDF,
 * сохраняет в MongoDB GridFS с метаданными, публикует pdf.ready с pdfId.
 * <p>
 * Идемпотентность по eventId: уникальный индекс в коллекции pdf_documents
 * не даёт создать дубль при повторной доставке. Если документ с таким eventId
 * уже существует, consumer сохраняет метаданные повторно не будет — сервис
 * вернёт существующий, и pdf.ready будет опубликован уже ранее.
 */
@Component
public class ExportPdfConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExportPdfConsumer.class);

    private final PdfDocumentService documentService;
    private final PdfGenerator pdfGenerator;
    private final PdfReadyPublisher pdfReadyPublisher;
    private final ScenarioExportClient scenarioExportClient;

    public ExportPdfConsumer(PdfDocumentService documentService,
                             PdfGenerator pdfGenerator,
                             PdfReadyPublisher pdfReadyPublisher,
                             ScenarioExportClient scenarioExportClient) {
        this.documentService = documentService;
        this.pdfGenerator = pdfGenerator;
        this.pdfReadyPublisher = pdfReadyPublisher;
        this.scenarioExportClient = scenarioExportClient;
    }

    @RabbitListener(queues = RabbitConfig.EXPORT_PDF_Q)
    public void on(ExportPdfRequested event) {
        validate(event);

        dev.nosurprise.pdf.domain.PdfDocument saved;
        if (documentService.existsByEventId(event.eventId().toString())) {
            log.info("pdf export event {} already processed, re-publishing pdf.ready", event.eventId());
            saved = documentService.findByEventId(event.eventId().toString());
        } else {
            try {
                ScenarioExportData exportData = scenarioExportClient.fetchExportData(event.scenarioId(), event.ownerId());
                byte[] pdf = pdfGenerator.generate(event, exportData);
                String fileName = event.fileName();
                saved = documentService.save(
                        event.eventId().toString(),
                        event.ownerType(),
                        event.ownerId().toString(),
                        event.template(),
                        fileName,
                        pdf,
                        event.dataRef());
            } catch (RuntimeException ex) {
                log.error("failed to process pdf export event {}", event.eventId(), ex);
                throw ex;
            }
        }

        String fileName = saved.fileName();
        UUID pdfId = UUID.fromString(saved.id());
        pdfReadyPublisher.publish(new PdfReady(
                UUID.randomUUID(),
                event.occurredAt(),
                PdfReady.SCHEMA_VERSION,
                pdfId,
                saved.ownerType(),
                event.ownerId(),
                saved.template(),
                fileName,
                saved.sizeBytes(),
                saved.sha256(),
                saved.contentType(),
                event.scenarioId(),
                event.calcId()
        ));
    }

    private void validate(ExportPdfRequested event) {
        if (event == null || event.eventId() == null || event.ownerId() == null
                || event.ownerType() == null || event.template() == null
                || event.occurredAt() == null || event.fileName() == null) {
            throw new IllegalArgumentException("invalid ExportPdfRequested event");
        }
    }
}
