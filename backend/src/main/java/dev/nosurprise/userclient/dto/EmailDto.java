package dev.nosurprise.userclient.dto;

/** GET /internal/v1/users/{id}/email. */
public record EmailDto(String email, boolean emailVerified) {
}
