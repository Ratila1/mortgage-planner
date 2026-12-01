package dev.nosurprise.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Edge API gateway: routes /api, /oauth2 and /login/oauth2 to auth, user or core, validates the
 * RS256 access token against Auth's JWKS, passes the user identity in X-User-Id/X-User-Roles and
 * answers with ProblemDetail 401/403/404/5xx. It contains no business logic.
 */
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
