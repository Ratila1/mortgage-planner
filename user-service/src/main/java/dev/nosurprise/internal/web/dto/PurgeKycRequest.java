package dev.nosurprise.internal.web.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/** POST /internal/v1/kyc/purge: retention job in loan service purges document content by id. */
public record PurgeKycRequest(@NotNull List<UUID> documentIds) {
}
