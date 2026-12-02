package dev.nosurprise.pdf.generator;

import dev.nosurprise.common.event.ExportPdfRequested;
import dev.nosurprise.pdf.client.ScenarioExportData;
import dev.nosurprise.pdf.generator.PdfGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тест генерации PDF через OpenPDF (§генерация pdf-service).
 * Проверяет, что генерируемый файл начинается с сигнатуры %PDF и не пуст.
 */
class PdfGeneratorTest {

    private static ExportPdfRequested event() {
        return new ExportPdfRequested(
                UUID.randomUUID(), Instant.now(), ExportPdfRequested.SCHEMA_VERSION,
                UUID.randomUUID(), "scenario", "mortgage-scenario", "calc-123",
                "document.pdf", UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    @DisplayName("генерирует непустой PDF с корректным заголовком файла")
    void generatesPdf() {
        PdfGenerator generator = new PdfGenerator();
        byte[] pdf = generator.generate(event(), ScenarioExportData.empty());

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5)).startsWith("%PDF-");
    }

    @Test
    @DisplayName("writePdf записывает PDF в OutputStream")
    void writesToStream() throws Exception {
        PdfGenerator generator = new PdfGenerator();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        generator.writePdf(event(), ScenarioExportData.empty(), out);

        assertThat(out.toByteArray()).isNotEmpty();
        assertThat(new String(out.toByteArray(), 0, 5)).startsWith("%PDF-");
    }
}
