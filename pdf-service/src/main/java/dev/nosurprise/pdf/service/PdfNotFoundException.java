package dev.nosurprise.pdf.service;

/** PDF-файл не найден (ни метаданных, ни самого файла в GridFS). */
public class PdfNotFoundException extends RuntimeException {

    public PdfNotFoundException(String message) {
        super(message);
    }

    public PdfNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
