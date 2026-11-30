package dev.nosurprise.auth.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * JWT settings. The private key never leaves Auth: either PEM files are provided explicitly
 * (production) or generated on first start into the key directory (development).
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String keyDir,
        String privateKeyFile,
        String publicKeyFile,
        List<String> previousPublicKeyFiles,
        String issuer,
        String audience,
        Duration accessTtl,
        Duration refreshTtl,
        boolean allowGeneratedKeys) {

    public JwtProperties {
        if (keyDir == null || keyDir.isBlank()) {
            keyDir = "/data/jwt";
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "nosurprise-auth";
        }
        if (audience == null || audience.isBlank()) {
            audience = "nosurprise-api";
        }
        if (accessTtl == null || accessTtl.isZero() || accessTtl.isNegative()) {
            accessTtl = Duration.ofMinutes(15);
        }
        if (refreshTtl == null || refreshTtl.isZero() || refreshTtl.isNegative()) {
            refreshTtl = Duration.ofDays(30);
        }
    }
}
