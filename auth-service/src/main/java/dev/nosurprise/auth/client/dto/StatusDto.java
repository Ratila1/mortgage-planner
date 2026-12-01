package dev.nosurprise.auth.client.dto;

/** GET /internal/v1/users/{id}/status. */
public record StatusDto(boolean blocked, boolean emailVerified) {
}
