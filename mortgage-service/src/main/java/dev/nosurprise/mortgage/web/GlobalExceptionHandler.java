package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.calculator.InvalidCalculationException;
import dev.nosurprise.mortgage.service.CalcNotFoundException;
import dev.nosurprise.mortgage.service.OfferNotFoundException;
import dev.nosurprise.mortgage.service.PdfNotFoundException;
import dev.nosurprise.mortgage.service.PdfNotReadyException;
import dev.nosurprise.mortgage.service.ScenarioNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Глобальный обработчик ошибок для отображения деталей валидации. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static Map<String, Object> errorBody(int status, String error, String message) {
        return Map.of(
                "timestamp", Instant.now().toString(),
                "status", status,
                "error", error,
                "message", message
        );
    }

    @ExceptionHandler(CalcNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleCalcNotFound(CalcNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorBody(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(ScenarioNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleScenarioNotFound(ScenarioNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorBody(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(OfferNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleOfferNotFound(OfferNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorBody(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(PdfNotReadyException.class)
    public ResponseEntity<Map<String, Object>> handlePdfNotReady(PdfNotReadyException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(errorBody(409, "Conflict", ex.getMessage()));
    }

    @ExceptionHandler(PdfNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handlePdfNotFound(PdfNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorBody(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(InvalidCalculationException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidCalculation(InvalidCalculationException ex) {
        return ResponseEntity.badRequest().body(errorBody(400, "Bad Request", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationErrors(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        Map<String, Object> body = errorBody(400, "Bad Request", "Validation failed");
        body.put("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getConstraintViolations().forEach(violation ->
                errors.put(violation.getPropertyPath().toString(), violation.getMessage())
        );
        Map<String, Object> body = errorBody(400, "Bad Request", "Constraint violation");
        body.put("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        Map<String, Object> body = errorBody(400, "Bad Request", "Malformed JSON request");
        body.put("detail", ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        Map<String, Object> body = errorBody(400, "Bad Request",
                "Type mismatch for parameter '" + ex.getName() + "': " + ex.getValue() + " cannot be converted to " + ex.getRequiredType().getSimpleName());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
        Map<String, Object> body = errorBody(500, "Internal Server Error", "Internal server error");
        return ResponseEntity.internalServerError().body(body);
    }
}