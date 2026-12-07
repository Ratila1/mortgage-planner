package dev.nosurprise.loan.client;

public class UserBlockedException extends RuntimeException {
    public UserBlockedException() {
        super("user is blocked");
    }
}
