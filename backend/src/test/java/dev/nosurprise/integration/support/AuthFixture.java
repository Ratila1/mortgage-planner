package dev.nosurprise.integration.support;

import java.util.List;
import java.util.UUID;

/**
 * Accounts and access tokens for integration tests. Auth is a separate service now, so the fixture
 * writes accounts into the in-memory {@link TestUserClient} and mints RS256 access tokens with the
 * test keypair ({@link TestJwt}) instead of calling {@code /api/auth/*}.
 */
public final class AuthFixture {

    private final TestUserClient users;

    public AuthFixture(TestUserClient users) {
        this.users = users;
    }

    /** Registered and email-verified account; the token carries ROLE_USER. */
    public Account registerAndVerify(String prefix, String password) {
        String email = "it-" + prefix + "-" + UUID.randomUUID().toString().substring(0, 8)
                + "@nosurprise.test";
        UUID userId = users.register(email);
        users.markEmailVerified(userId);
        return new Account(userId, email, password, TestJwt.mint(userId, List.of("USER")));
    }

    /**
     * An already existing account (for example the ADMIN_EMAIL used by admin endpoints). Core has
     * no bootstrap admin anymore, so a missing account is created locally: ADMIN_EMAIL gets
     * ROLE_ADMIN, any other e-mail ROLE_USER.
     */
    public Account loginExisting(String email, String password) {
        UUID userId = users.findByEmail(email).orElseGet(() -> {
            UUID created = users.register(email);
            users.markEmailVerified(created);
            return created;
        });
        List<String> roles = AbstractIntegrationTest.ADMIN_EMAIL.equals(email)
                ? List.of("ADMIN")
                : List.of("USER");
        return new Account(userId, email, password, TestJwt.mint(userId, roles));
    }

    public record Account(UUID id, String email, String password, String accessToken) {
    }
}
