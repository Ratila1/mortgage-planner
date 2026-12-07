package dev.nosurprise.common.account;

/** The user is blocked by an admin → 403 USER_BLOCKED. */
public class UserBlockedException extends RuntimeException {
    public UserBlockedException() {
        super("user is blocked");
    }
}
