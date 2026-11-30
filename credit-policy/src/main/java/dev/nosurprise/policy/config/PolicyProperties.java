package dev.nosurprise.policy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

/**
 * Service settings. Access tokens are validated with the issuer's JWKS (RS256), the shared HS256
 * secret is no longer used. businessZone is the zone used to compute age on the calculation date.
 */
@ConfigurationProperties(prefix = "app.policy")
public record PolicyProperties(String jwtIssuer, String jwtAudience, ZoneId businessZone) {

    public PolicyProperties {
        if (jwtIssuer == null || jwtIssuer.isBlank()) {
            jwtIssuer = "nosurprise-auth";
        }
        if (jwtAudience == null || jwtAudience.isBlank()) {
            jwtAudience = "nosurprise-api";
        }
        if (businessZone == null) {
            businessZone = ZoneId.of("Europe/Minsk");
        }
    }
}
