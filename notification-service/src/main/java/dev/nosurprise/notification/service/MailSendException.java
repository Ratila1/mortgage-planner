package dev.nosurprise.notification.service;

import dev.nosurprise.common.exception.ApplicationException;

/** Исключение при ошибке отправки email. */
public class MailSendException extends ApplicationException {
    public MailSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
