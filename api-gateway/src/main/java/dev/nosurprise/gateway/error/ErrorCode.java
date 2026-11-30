package dev.nosurprise.gateway.error;

/** Stable error codes returned in the {@code code} field of gateway ProblemDetail responses. */
public enum ErrorCode {
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_FOUND,
    RATE_LIMITED,
    METHOD_NOT_ALLOWED,
    DEPENDENCY_UNAVAILABLE,
    GATEWAY_TIMEOUT,
    INTERNAL_ERROR
}
