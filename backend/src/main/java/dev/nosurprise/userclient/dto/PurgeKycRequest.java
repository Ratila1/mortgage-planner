package dev.nosurprise.userclient.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/** POST /internal/v1/kyc/purge. */
public record PurgeKycRequest(@NotNull List<UUID> documentIds) {
}
