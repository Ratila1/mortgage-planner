package dev.nosurprise.kyc;

import java.time.Instant;
import java.util.UUID;

/** KYC document content with metadata, returned by the internal API. */
public record KycDocumentContent(KycMetadata metadata, byte[] bytes) {
}
