package dev.nosurprise.pdf.consumer;

import dev.nosurprise.common.event.ExportPdfRequested;
import dev.nosurprise.pdf.client.ScenarioExportClient;
import dev.nosurprise.pdf.client.ScenarioExportData;
import dev.nosurprise.pdf.generator.PdfGenerator;
import dev.nosurprise.pdf.publisher.PdfReadyPublisher;
import dev.nosurprise.pdf.service.PdfDocumentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-тест ExportPdfConsumer: проверка идемпотентности, генерации, сохранения и публикации pdf.ready.
 */
class ExportPdfConsumerTest {

    @Test
    @DisplayName("валидное событие генерирует PDF, сохраняет метаданные и публикует pdf.ready")
    void success() {
        ExportPdfRequested event = new ExportPdfRequested(
                UUID.randomUUID(), Instant.now(), ExportPdfRequested.SCHEMA_VERSION,
                UUID.randomUUID(), "scenario", "mortgage-scenario", "calc-123",
                "doc.pdf", UUID.randomUUID(), UUID.randomUUID());

        PdfDocumentService documentService = mock(PdfDocumentService.class);
        PdfGenerator pdfGenerator = mock(PdfGenerator.class);
        PdfReadyPublisher pdfReadyPublisher = mock(PdfReadyPublisher.class);
        ScenarioExportClient scenarioExportClient = mock(ScenarioExportClient.class);

        when(documentService.existsByEventId(anyString())).thenReturn(false);
        when(scenarioExportClient.fetchExportData(any(UUID.class), any(UUID.class)))
                .thenReturn(ScenarioExportData.empty());
        when(pdfGenerator.generate(any(ExportPdfRequested.class), any(ScenarioExportData.class))).thenReturn(new byte[]{1, 2, 3});
        dev.nosurprise.pdf.domain.PdfDocument saved = new dev.nosurprise.pdf.domain.PdfDocument(
                UUID.randomUUID().toString(), event.eventId().toString(), "scenario", event.ownerId().toString(),
                event.dataRef(), "mortgage-scenario", "doc.pdf", "gridfs-1",
                "application/pdf", 3, "sha", Instant.now());
        when(documentService.save(anyString(), anyString(), anyString(), anyString(), anyString(), any(byte[].class),
                anyString()))
                .thenReturn(saved);

        ExportPdfConsumer consumer = new ExportPdfConsumer(documentService, pdfGenerator, pdfReadyPublisher, scenarioExportClient);
        consumer.on(event);

        verify(documentService).save(anyString(), anyString(), anyString(), anyString(), anyString(),
                any(byte[].class), anyString());
        verify(pdfReadyPublisher).publish(any(dev.nosurprise.common.event.PdfReady.class));
    }

    @Test
    @DisplayName("повторное событие с тем же eventId пропускается (идемпотентность)")
    void duplicateSkipped() {
        ExportPdfRequested event = new ExportPdfRequested(
                UUID.randomUUID(), Instant.now(), ExportPdfRequested.SCHEMA_VERSION,
                UUID.randomUUID(), "scenario", "mortgage-scenario", "calc-123",
                "doc.pdf", UUID.randomUUID(), UUID.randomUUID());

        PdfDocumentService documentService = mock(PdfDocumentService.class);
        PdfGenerator pdfGenerator = mock(PdfGenerator.class);
        PdfReadyPublisher pdfReadyPublisher = mock(PdfReadyPublisher.class);
        ScenarioExportClient scenarioExportClient = mock(ScenarioExportClient.class);

        when(documentService.existsByEventId(anyString())).thenReturn(true);
        dev.nosurprise.pdf.domain.PdfDocument existing = new dev.nosurprise.pdf.domain.PdfDocument(
                UUID.randomUUID().toString(), event.eventId().toString(), "scenario", event.ownerId().toString(),
                event.dataRef(), "mortgage-scenario", "doc.pdf", "gridfs-1",
                "application/pdf", 3, "sha", Instant.now());
        when(documentService.findByEventId(anyString())).thenReturn(existing);

        ExportPdfConsumer consumer = new ExportPdfConsumer(documentService, pdfGenerator, pdfReadyPublisher, scenarioExportClient);
        consumer.on(event);

        verify(documentService, never()).save(anyString(), anyString(), anyString(), anyString(), anyString(),
                any(byte[].class), anyString());
        // Повторная доставка не пересоздаёт PDF, но гарантирует публикацию pdf.ready.
        verify(pdfReadyPublisher).publish(any(dev.nosurprise.common.event.PdfReady.class));
    }

    @Test
    @DisplayName("невалидное событие выбрасывает IllegalArgumentException")
    void invalidEventThrows() {
        PdfDocumentService documentService = mock(PdfDocumentService.class);
        PdfGenerator pdfGenerator = mock(PdfGenerator.class);
        PdfReadyPublisher pdfReadyPublisher = mock(PdfReadyPublisher.class);
        ScenarioExportClient scenarioExportClient = mock(ScenarioExportClient.class);

        ExportPdfConsumer consumer = new ExportPdfConsumer(documentService, pdfGenerator, pdfReadyPublisher, scenarioExportClient);

        assertThatThrownBy(() -> consumer.on(new ExportPdfRequested(null, Instant.now(),
                ExportPdfRequested.SCHEMA_VERSION, UUID.randomUUID(), "scenario", "t", "c", "f",
                UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
