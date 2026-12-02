package dev.nosurprise.loan.config;

public class InternalServiceTokenProvider {

    private final String token;

    public InternalServiceTokenProvider(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("SERVICE_TOKEN is required for internal service calls");
        }
        this.token = token;
    }

    public String token() {
        return token;
    }
}
