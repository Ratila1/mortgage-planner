package dev.nosurprise.auth.service;

import dev.nosurprise.auth.client.UserClient;
import dev.nosurprise.auth.client.dto.IdentityDto;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Email confirmation plus an immediate login. The token is single-use: the account is confirmed
 * through the User internal API and only then is the token deleted and the session issued.
 * Unknown/expired token, unknown user or a deleted account → 400 VERIFY_TOKEN_INVALID.
 * A blocked account gets 403 USER_BLOCKED and no tokens.
 */
@Service
public class VerificationService {

    private final VerificationTokenStore tokenStore;
    private final UserClient userClient;
    private final SessionIssuer sessionIssuer;

    public VerificationService(VerificationTokenStore tokenStore, UserClient userClient,
                               SessionIssuer sessionIssuer) {
        this.tokenStore = tokenStore;
        this.userClient = userClient;
        this.sessionIssuer = sessionIssuer;
    }

    public LoginResult consume(String token, String issuedIp) {
        UUID userId = tokenStore.read(token).orElseThrow(VerifyTokenInvalidException::new);
        IdentityDto identity = userClient.findById(userId).orElseThrow(VerifyTokenInvalidException::new);
        if (identity.blocked()) {
            throw new UserBlockedException();
        }
        // Confirmation is mandatory before the session: if User is unavailable, the caller gets 503
        // and no token is issued.
        userClient.markEmailVerified(userId);
        tokenStore.delete(token);
        return sessionIssuer.issue(confirmed(identity), issuedIp);
    }

    private static IdentityDto confirmed(IdentityDto identity) {
        return new IdentityDto(identity.id(), identity.email(), true, identity.provider(), identity.blocked(),
                identity.roles());
    }
}
