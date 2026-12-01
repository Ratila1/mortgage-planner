package dev.nosurprise.pdf.web;

import dev.nosurprise.pdf.service.PdfNotFoundException;
import dev.nosurprise.pdf.service.PdfNotReadyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PdfExceptionHandler {

    @ExceptionHandler(PdfNotFoundException.class)
    public ProblemDetail handleNotFound(PdfNotFoundException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        detail.setTitle("Not Found");
        detail.setProperty("code", "PDF_NOT_FOUND");
        return detail;
    }

    @ExceptionHandler(PdfNotReadyException.class)
    public ProblemDetail handleNotReady(PdfNotReadyException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        detail.setTitle("Not Ready");
        detail.setProperty("code", "PDF_NOT_READY");
        return detail;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "internal server error");
        detail.setTitle("Internal Server Error");
        detail.setProperty("code", "INTERNAL_ERROR");
        return detail;
    }
}