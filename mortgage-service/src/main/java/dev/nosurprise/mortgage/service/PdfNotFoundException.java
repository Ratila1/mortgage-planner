package dev.nosurprise.mortgage.service;

/** PDF для сценария не найден (нет метаданных/файла). */
public class PdfNotFoundException extends RuntimeException {
    public PdfNotFoundException(String message) {
        super(message);
    }
}
