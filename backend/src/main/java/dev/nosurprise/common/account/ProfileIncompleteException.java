package dev.nosurprise.common.account;

/** The customer profile is not filled in → 409 PROFILE_INCOMPLETE. */
public class ProfileIncompleteException extends RuntimeException {
    public ProfileIncompleteException() {
        super("customer profile is not filled in");
    }
}
