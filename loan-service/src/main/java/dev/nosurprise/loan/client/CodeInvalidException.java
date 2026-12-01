package dev.nosurprise.loan.client;

public class CodeInvalidException extends RuntimeException {
    public CodeInvalidException(String message) {
        super(message);
    }
}
