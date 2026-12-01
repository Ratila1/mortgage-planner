package dev.nosurprise.auth.service;

import dev.nosurprise.auth.client.dto.IdentityDto;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

/**
 * Issues a refresh token + access token pair for an identity: the refresh snapshot (roles,
 * emailVerified, provider) is stored in Redis so /refresh never calls the User service.
 */
@Component
public class SessionIssuer {

    private final TokenService tokenService;
    private final RefreshTokenService refreshTokenService;
    private final JwtProperties properties;
    private final Clock clock;

    public SessionIssuer(TokenService tokenService, RefreshTokenService refreshTokenService,
                         JwtProperties properties, Clock clock) {
        this.tokenService = tokenService;
        this.refreshTokenService = refreshTokenService;
        this.properties = properties;
        this.clock = clock;
    }

    public LoginResult issue(IdentityDto identity, String issuedIp) {
        IssuedRefreshToken refresh = issueRefresh(identity, issuedIp);
        String accessToken = tokenService.generate(identity.id(), roles(identity));
        return new LoginResult(accessToken, properties.accessTtl().toSeconds(), refresh.cookieValue());
    }

    public IssuedRefreshToken issueRefresh(IdentityDto identity, String issuedIp) {
        return refreshTokenService.issue(identity.id(), metadata(identity, issuedIp));
    }

    public LoginResult issueFromRefresh(IssuedRefreshToken refresh, List<String> roles) {
        return new LoginResult(tokenService.generate(refresh.userId(), roles),
                properties.accessTtl().toSeconds(), refresh.cookieValue());
    }

    public RefreshMetadata metadata(IdentityDto identity, String issuedIp) {
        return new RefreshMetadata(clock.instant(), issuedIp, roles(identity), identity.emailVerified(),
                identity.provider());
    }

    private static List<String> roles(IdentityDto identity) {
        return identity.roles() == null ? List.of() : identity.roles();
    }
}
