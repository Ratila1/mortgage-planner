package dev.nosurprise.pdf.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тест PdfExceptionHandler: PdfNotFoundException -> 404,
 * PdfNotReadyException -> 409, общие исключения -> 500.
 */
class PdfExceptionHandlerTest {

    private final PdfExceptionHandler handler = new PdfExceptionHandler();

    @Test
    @DisplayName("PdfNotFoundException возвращает 404 с кодом PDF_NOT_FOUND")
    void handleNotFound() {
        ProblemDetail detail = handler.handleNotFound(
                new dev.nosurprise.pdf.service.PdfNotFoundException("pdf not found: doc-1"));

        assertThat(detail.getStatus().value()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(detail.getTitle()).isEqualTo("Not Found");
        assertThat(detail.getDetail()).isEqualTo("pdf not found: doc-1");
        assertThat(detail.getProperties().get("code")).isEqualTo("PDF_NOT_FOUND");
    }

    @Test
    @DisplayName("PdfNotReadyException возвращает 409 с кодом PDF_NOT_READY")
    void handleNotReady() {
        ProblemDetail detail = handler.handleNotReady(
                new dev.nosurprise.pdf.service.PdfNotReadyException("pdf not ready"));

        assertThat(detail.getStatus().value()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(detail.getTitle()).isEqualTo("Not Ready");
        assertThat(detail.getDetail()).isEqualTo("pdf not ready");
        assertThat(detail.getProperties().get("code")).isEqualTo("PDF_NOT_READY");
    }

    @Test
    @DisplayName("общее исключение возвращает 500 с кодом INTERNAL_ERROR")
    void handleGeneric() {
        ProblemDetail detail = handler.handleGeneric(new IllegalStateException("boom"));

        assertThat(detail.getStatus().value()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(detail.getTitle()).isEqualTo("Internal Server Error");
        assertThat(detail.getDetail()).isEqualTo("internal server error");
        assertThat(detail.getProperties().get("code")).isEqualTo("INTERNAL_ERROR");
    }
}
