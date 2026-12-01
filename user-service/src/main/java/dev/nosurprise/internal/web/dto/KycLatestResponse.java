package dev.nosurprise.internal.web.dto;

import dev.nosurprise.kyc.KycMetadata;

import java.time.Instant;
import java.util.UUID;

/** GET /internal/v1/users/{id}/kyc/latest: metadata plus whether the content is still available. */
public record KycLatestResponse(UUID id, String contentType, int sizeBytes, String sha256, Instant uploadedAt,
                                boolean contentAvailable) {

    public static KycLatestResponse from(KycMetadata metadata) {
        return new KycLatestResponse(metadata.id(), metadata.contentType(), metadata.sizeBytes(),
                metadata.sha256(), metadata.uploadedAt(), metadata.contentAvailable());
    }
}
