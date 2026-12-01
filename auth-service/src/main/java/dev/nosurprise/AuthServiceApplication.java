package dev.nosurprise;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Auth service: register/verify-email/magic link/login/refresh/logout and OAuth2. It issues
 * RS256 access tokens and publishes JWKS, owns no SQL database, and keeps refresh, verification,
 * magic-link and rate-limit state in Redis. Identity comes from the User internal API.
 */
@SpringBootApplication
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
