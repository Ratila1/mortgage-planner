package dev.nosurprise.common.kyc;

import java.time.Instant;
import java.util.UUID;

/** KYC document metadata without content: used for application submission and snapshots. */
public record KycMetadata(UUID id, String contentType, int sizeBytes, String sha256, Instant uploadedAt,
                          boolean contentAvailable) {
}
