package dev.nosurprise.internal.web.dto;

/** GET /internal/v1/users/{id}/status. */
public record StatusResponse(boolean blocked, boolean emailVerified) {
}
