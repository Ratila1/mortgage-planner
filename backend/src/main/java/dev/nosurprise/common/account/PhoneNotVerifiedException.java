package dev.nosurprise.common.account;

/** The profile phone is not confirmed by an SMS code → 409 PHONE_NOT_VERIFIED. */
public class PhoneNotVerifiedException extends RuntimeException {
    public PhoneNotVerifiedException() {
        super("phone is not verified");
    }
}
