package dev.nosurprise.auth.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Access token: RS256 with a kid header, claims iss/aud/sub/roles/iat/exp/jti, TTL 15 minutes.
 * Only Auth signs tokens; the private key never leaves this service.
 */
@Component
public class TokenService {

    private final JwtKeyProvider keyProvider;
    private final JwtProperties properties;
    private final Clock clock;

    public TokenService(JwtKeyProvider keyProvider, JwtProperties properties, Clock clock) {
        this.keyProvider = keyProvider;
        this.properties = properties;
        this.clock = clock;
    }

    public String generate(UUID userId, Collection<String> roles) {
        Instant now = clock.instant();
        List<String> roleNames = roles == null ? List.of() : List.copyOf(roles);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.issuer())
                .audience(properties.audience())
                .subject(userId.toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(properties.accessTtl())))
                .jwtID(UUID.randomUUID().toString())
                .claim("roles", roleNames)
                .build();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID(keyProvider.activeKid())
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(new RSASSASigner(keyProvider.activeKey()));
        } catch (JOSEException ex) {
            throw new IllegalStateException("JWT signing failed", ex);
        }
        return jwt.serialize();
    }
}
