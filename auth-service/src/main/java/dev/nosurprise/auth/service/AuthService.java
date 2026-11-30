package dev.nosurprise.auth.service;

import dev.nosurprise.auth.client.UserClient;
import dev.nosurprise.auth.client.dto.IdentityDto;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.UUID;

/**
 * Login / refresh / logout.
 * - Login: verification of the password happens in the User service; the same error is returned for
 *   an unknown email and a wrong password. Unverified email and blocked accounts are rejected.
 * - Refresh: rotation of the opaque token; no call to the User service, only the Redis blocked flag.
 * - Logout: revokes the current refresh token; a missing cookie is idempotent.
 */
@Service
public class AuthService {

    private final UserClient userClient;
    private final RefreshTokenService refreshTokenService;
    private final BlockedFlagStore blockedFlags;
    private final SessionIssuer sessionIssuer;

    public AuthService(UserClient userClient, RefreshTokenService refreshTokenService,
                       BlockedFlagStore blockedFlags, SessionIssuer sessionIssuer) {
        this.userClient = userClient;
        this.refreshTokenService = refreshTokenService;
        this.blockedFlags = blockedFlags;
        this.sessionIssuer = sessionIssuer;
    }

    public LoginResult login(String email, String password, String issuedIp) {
        IdentityDto identity = userClient.verifyCredentials(normalize(email), password);
        if (!identity.emailVerified()) {
            throw new EmailNotVerifiedException();
        }
        if (identity.blocked()) {
            throw new UserBlockedException();
        }
        return sessionIssuer.issue(identity, issuedIp);
    }

    public LoginResult refresh(String refreshCookieValue, String issuedIp) {
        if (refreshCookieValue == null) {
            throw new InvalidRefreshTokenException();
        }
        UUID userId = refreshTokenService.userIdFrom(refreshCookieValue);
        // No User call on the hot path: the blocked flag is maintained by user.blocked/unblocked events.
        if (blockedFlags.isBlocked(userId)) {
            throw new UserBlockedException();
        }
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(refreshCookieValue, issuedIp);
        return sessionIssuer.issueFromRefresh(rotated.issued(), rotated.metadata().roles());
    }

    public void logout(String refreshCookieValue) {
        if (refreshCookieValue == null) {
            return;
        }
        try {
            refreshTokenService.revoke(refreshCookieValue);
        } catch (InvalidRefreshTokenException ex) {
            // Logout is idempotent: a malformed/expired cookie is not an error, the cookie is cleared anyway.
        }
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
