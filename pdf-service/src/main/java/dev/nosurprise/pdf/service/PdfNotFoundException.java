package dev.nosurprise.pdf.service;

import dev.nosurprise.common.exception.ApplicationException;

/** PDF-файл не найден (ни метаданных, ни самого файла в GridFS). */
public class PdfNotFoundException extends ApplicationException {

    public PdfNotFoundException(String message) {
        super(message);
    }

    public PdfNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
