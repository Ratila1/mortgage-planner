package dev.nosurprise.internal.web.dto;

/** GET /internal/v1/users/{id}/email. */
public record EmailResponse(String email, boolean emailVerified) {
}
