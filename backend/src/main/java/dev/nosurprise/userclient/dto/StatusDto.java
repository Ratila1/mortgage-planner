package dev.nosurprise.userclient.dto;

/** GET /internal/v1/users/{id}/status. */
public record StatusDto(boolean blocked, boolean emailVerified) {
}
