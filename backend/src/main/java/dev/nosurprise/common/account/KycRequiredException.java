package dev.nosurprise.common.account;

/** There is no usable passport photo (not uploaded or purged by retention) → 409 KYC_REQUIRED. */
public class KycRequiredException extends RuntimeException {
    public KycRequiredException() {
        super("passport photo is required");
    }
}
