package dev.nosurprise.pdf.service;

/** PDF ещё не сгенерирован (метка метаданных есть, но файл ещё не готов / отсутствует). */
public class PdfNotReadyException extends RuntimeException {

    public PdfNotReadyException(String message) {
        super(message);
    }
}
