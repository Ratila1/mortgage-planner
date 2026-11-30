package dev.nosurprise.blacklist.common;

/** Коды ошибок API сервиса чёрного списка (поле code в ProblemDetail). */
public enum ErrorCode {
    VALIDATION_FAILED,
    INVALID_REQUEST_BODY,
    UNAUTHORIZED,
    INVALID_SERVICE_KEY,
    FORBIDDEN,
    NOT_FOUND,
    CONCURRENT_MODIFICATION,
    BLACKLIST_ENTRY_NOT_FOUND,
    BLACKLIST_KEY_REQUIRED,
    SERVICE_UNAVAILABLE,
    INTERNAL_ERROR
}
