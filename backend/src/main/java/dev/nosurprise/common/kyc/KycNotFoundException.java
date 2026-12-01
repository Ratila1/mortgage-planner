package dev.nosurprise.common.kyc;

/** The document does not exist or its content was already purged → 404 KYC_NOT_FOUND. */
public class KycNotFoundException extends RuntimeException {
    public KycNotFoundException() {
        super("passport photo not found");
    }
}
