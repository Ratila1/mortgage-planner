package dev.nosurprise.common.kyc;

/** Passport photo content for an admin view or a contract snapshot. */
public record KycContent(byte[] bytes, String contentType) {
}
