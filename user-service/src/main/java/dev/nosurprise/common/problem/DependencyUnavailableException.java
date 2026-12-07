package dev.nosurprise.common.problem;

/** A required dependency (another service) is unavailable: fail closed with 503. */
public class DependencyUnavailableException extends RuntimeException {

    public DependencyUnavailableException(String message) {
        super(message);
    }
}
