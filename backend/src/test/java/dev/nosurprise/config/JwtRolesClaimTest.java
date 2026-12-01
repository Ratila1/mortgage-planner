package dev.nosurprise.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Access tokens are RS256/JWKS tokens from Auth with a {@code roles} claim. Core maps that claim to
 * ROLE_* authorities (otherwise /api/admin/** would reject an admin) and validates issuer/audience
 * in SecurityConfig. This replaces the removed HS256 roles test of the monolith.
 */
class JwtRolesClaimTest {

    private final JwtAuthenticationConverter converter = new SecurityConfig().jwtAuthenticationConverter();

    @Test
    @DisplayName("claim roles=[ADMIN,USER] → authorities ROLE_ADMIN и ROLE_USER")
    void rolesBecomeRoleAuthorities() {
        AbstractAuthenticationToken authentication = converter.convert(token(List.of("ADMIN", "USER")));

        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    @DisplayName("токен без claim roles не даёт ролей (только аутентификация)")
    void tokenWithoutRolesHasNoAuthorities() {
        AbstractAuthenticationToken authentication = converter.convert(token(null));

        // Spring Security 7 adds its own FACTOR_BEARER authority; only ROLE_* matter here.
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .noneMatch(authority -> authority.startsWith("ROLE_"));
        assertThat(authentication.isAuthenticated()).isTrue();
    }

    private static Jwt token(List<String> roles) {
        Jwt.Builder builder = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .issuer("nosurprise-auth")
                .audience(List.of("nosurprise-api"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60));
        if (roles != null) {
            builder.claim("roles", roles);
        }
        return builder.build();
    }
}
