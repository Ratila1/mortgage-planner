package dev.nosurprise.common.exception;

/**
 * Базовоеunchecked доменное исключение для всех ошибок приложения.
 * Наследуется всеми доменными исключениями сервисов, чтобы граница
 * могла отличить "наши" ошибки от инфраструктурных (RuntimeException, etc).
 */
public class ApplicationException extends RuntimeException {

    public ApplicationException(String message) {
        super(message);
    }

    public ApplicationException(String message, Throwable cause) {
        super(message, cause);
    }
}
