package dev.nosurprise.pdf.service;

import dev.nosurprise.common.exception.ApplicationException;

/** PDF ещё не сгенерирован (метка метаданных есть, но файл ещё не готов / отсутствует). */
public class PdfNotReadyException extends ApplicationException {

    public PdfNotReadyException(String message) {
        super(message);
    }
}
