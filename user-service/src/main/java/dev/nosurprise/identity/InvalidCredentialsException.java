package dev.nosurprise.identity;

/** Wrong email or password: one error for both so account existence is not revealed. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("invalid email or password");
    }
}
