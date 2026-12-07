package dev.nosurprise.common.security;

import dev.nosurprise.common.problem.InvalidPrincipalException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Resolves the authenticated user id from the JWT subject; a malformed subject is a 401, not a 500. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static UUID id(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new InvalidPrincipalException();
        }
    }
}
