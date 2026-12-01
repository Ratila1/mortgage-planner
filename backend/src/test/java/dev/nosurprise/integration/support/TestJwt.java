package dev.nosurprise.integration.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Test-only RS256 keypair and access-token minter. Core validates access tokens against Auth's
 * JWKS; integration tests do not start Auth, so they sign tokens with this key and the test
 * {@code JwtDecoder} verifies them with the matching public key.
 */
public final class TestJwt {

    public static final String ISSUER = "nosurprise-auth";
    public static final String AUDIENCE = "nosurprise-api";
    public static final String KEY_ID = "integration-test-key";

    /** Longer than any integration test run: token expiry must not fail unrelated scenarios. */
    private static final Duration TTL = Duration.ofHours(2);
    private static final KeyPair KEY_PAIR = generateKeyPair();

    private TestJwt() {
    }

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) KEY_PAIR.getPublic();
    }

    /** Access token: sub = userId, roles = names without the ROLE_ prefix, iss/aud as in production. */
    public static String mint(UUID userId, List<String> roles) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .subject(userId.toString())
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(TTL)));
        if (roles != null && !roles.isEmpty()) {
            claims.claim("roles", roles);
        }
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY_ID).build(), claims.build());
        try {
            jwt.sign(new RSASSASigner((RSAPrivateKey) KEY_PAIR.getPrivate()));
        } catch (JOSEException ex) {
            throw new IllegalStateException("test access token signing failed", ex);
        }
        return jwt.serialize();
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("test RSA keypair generation failed", ex);
        }
    }
}
