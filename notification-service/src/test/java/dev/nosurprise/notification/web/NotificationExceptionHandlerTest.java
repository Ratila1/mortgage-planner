package dev.nosurprise.notification.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тест NotificationExceptionHandler: IllegalArgumentException -> 400,
 * общие исключения -> 500, теле в формате ProblemDetail.
 */
class NotificationExceptionHandlerTest {

    private final NotificationExceptionHandler handler = new NotificationExceptionHandler();

    @Test
    @DisplayName("IllegalArgumentException возвращает 400 с кодом BAD_REQUEST")
    void handleIllegalArgument() {
        ProblemDetail detail = handler.handleIllegalArgument(
                new IllegalArgumentException("bad uuid"));

        assertThat(detail.getStatus().value()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(detail.getTitle()).isEqualTo("Bad Request");
        assertThat(detail.getDetail()).isEqualTo("bad uuid");
        assertThat(detail.getProperties().get("code")).isEqualTo("BAD_REQUEST");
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
