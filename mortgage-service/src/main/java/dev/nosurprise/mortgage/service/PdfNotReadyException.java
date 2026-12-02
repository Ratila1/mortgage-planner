package dev.nosurprise.mortgage.service;

/** PDF для сценария ещё готовится (export.pdf.requested обработан, но документа нет). */
public class PdfNotReadyException extends RuntimeException {
    public PdfNotReadyException(String message) {
        super(message);
    }
}
