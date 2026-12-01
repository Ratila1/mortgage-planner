package dev.nosurprise.common.problem;

/** Stable error codes of the auth API: returned in the {@code code} field of the ProblemDetail. */
public enum ErrorCode {
    VALIDATION_FAILED,
    INVALID_REQUEST_BODY,
    INVALID_CREDENTIALS,
    EMAIL_NOT_VERIFIED,
    USER_BLOCKED,
    VERIFY_TOKEN_INVALID,
    INVALID_REFRESH_TOKEN,
    OTP_INVALID,
    RATE_LIMITED,
    RATE_LIMIT_UNAVAILABLE,
    UNAUTHORIZED,
    FORBIDDEN,
    DEPENDENCY_UNAVAILABLE,
    METHOD_NOT_ALLOWED,
    NOT_FOUND,
    INTERNAL_ERROR
}
