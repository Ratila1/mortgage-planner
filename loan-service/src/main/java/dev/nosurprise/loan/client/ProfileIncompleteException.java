package dev.nosurprise.loan.client;

public class ProfileIncompleteException extends RuntimeException {
    public ProfileIncompleteException() {
        super("profile incomplete");
    }
}
