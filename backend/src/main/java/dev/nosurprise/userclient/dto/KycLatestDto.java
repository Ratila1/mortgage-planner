package dev.nosurprise.userclient.dto;

import dev.nosurprise.common.kyc.KycMetadata;

import java.time.Instant;
import java.util.UUID;

/** GET /internal/v1/users/{id}/kyc/latest. */
public record KycLatestDto(UUID id, String contentType, int sizeBytes, String sha256, Instant uploadedAt,
                           boolean contentAvailable) {

    public KycMetadata toMetadata() {
        return new KycMetadata(id, contentType, sizeBytes, sha256, uploadedAt, contentAvailable);
    }
}
