package dev.nosurprise.loan.client;

public class PhoneNotVerifiedException extends RuntimeException {
    public PhoneNotVerifiedException() {
        super("phone not verified");
    }
}
