package dev.nosurprise.notification.service;

import dev.nosurprise.common.exception.ApplicationException;

/** Исключение когда шаблон письма не найден. */
public class MailTemplateNotFoundException extends ApplicationException {
    public MailTemplateNotFoundException(String message) {
        super(message);
    }
}
