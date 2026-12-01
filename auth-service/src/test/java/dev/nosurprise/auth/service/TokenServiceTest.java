package dev.nosurprise.auth.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Access-token contract: RS256, kid of the active key, iss/aud/sub/roles/iat/exp/jti, 15 minute TTL.
 * The signature is verified with the public key from the provider, i.e. the exact material the
 * JWKS endpoint publishes.
 */
class TokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID USER_ID = UUID.fromString("5f1b1c1e-6a0f-4d1d-9a5c-2f7a1a0b9c11");

    @TempDir
    private Path keyDir;

    @Test
    void generatedTokenHasRs256KidAndTheExpectedClaims() throws Exception {
        JwtProperties properties = properties();
        JwtKeyProvider keyProvider = new JwtKeyProvider(properties);
        TokenService tokenService = new TokenService(keyProvider, properties,
                Clock.fixed(NOW, ZoneOffset.UTC));

        SignedJWT jwt = SignedJWT.parse(tokenService.generate(USER_ID, List.of("ADMIN", "USER")));

        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(keyProvider.activeKid());
        assertThat(jwt.verify(new RSASSAVerifier(keyProvider.activeKey().toRSAPublicKey()))).isTrue();

        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo("nosurprise-auth-test");
        assertThat(claims.getAudience()).containsExactly("nosurprise-api-test");
        assertThat(claims.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(claims.getStringListClaim("roles")).containsExactly("ADMIN", "USER");
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getIssueTime().toInstant()).isEqualTo(NOW);
        assertThat(claims.getExpirationTime().toInstant()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime())
                .isEqualTo(Duration.ofMinutes(15).toMillis());
    }

    @Test
    void absentRolesBecomeAnEmptyClaimInsteadOfNull() throws Exception {
        JwtProperties properties = properties();
        TokenService tokenService = new TokenService(new JwtKeyProvider(properties), properties,
                Clock.fixed(NOW, ZoneOffset.UTC));

        JWTClaimsSet claims = SignedJWT.parse(tokenService.generate(USER_ID, null)).getJWTClaimsSet();

        assertThat(claims.getStringListClaim("roles")).isEmpty();
    }

    private JwtProperties properties() {
        return new JwtProperties(keyDir.toString(), null, null, List.of(),
                "nosurprise-auth-test", "nosurprise-api-test", Duration.ofMinutes(15), Duration.ofDays(30), true);
    }
}
