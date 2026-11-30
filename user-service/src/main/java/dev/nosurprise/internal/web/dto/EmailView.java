package dev.nosurprise.internal.web.dto;

import java.util.UUID;

/** One entry of GET /internal/v1/users/emails (batch lookup for notifications). */
public record EmailView(UUID id, String email, boolean emailVerified) {
}
