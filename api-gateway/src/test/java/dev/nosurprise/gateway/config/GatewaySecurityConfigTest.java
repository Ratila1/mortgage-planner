package dev.nosurprise.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The authentication entry point answers 503 instead of 401 when the failure is a JWKS retrieval
 * problem: the presented token may be valid, the keys simply are not available yet.
 */
class GatewaySecurityConfigTest {

    @Test
    void connectionFailureWhileFetchingKeysCountsAsUnavailable() {
        assertThat(GatewaySecurityConfig.isJwksUnavailable(new ConnectException("connection refused"))).isTrue();
        assertThat(GatewaySecurityConfig.isJwksUnavailable(
                new RuntimeException("decode failed", new ConnectException("connection refused")))).isTrue();
    }

    @Test
    void unknownHostAndTimeoutCountAsUnavailable() {
        assertThat(GatewaySecurityConfig.isJwksUnavailable(new UnknownHostException("auth-service"))).isTrue();
        assertThat(GatewaySecurityConfig.isJwksUnavailable(
                new RuntimeException("decode failed", new TimeoutException("read timed out")))).isTrue();
    }

    @Test
    void remoteKeySourceFailureCountsAsUnavailableByName() {
        assertThat(GatewaySecurityConfig.isJwksUnavailable(
                new RuntimeException("decode failed", new RemoteKeySourceException()))).isTrue();
    }

    @Test
    void invalidTokenIsNotAKeyAvailabilityProblem() {
        assertThat(GatewaySecurityConfig.isJwksUnavailable(new JwtException("invalid token"))).isFalse();
        assertThat(GatewaySecurityConfig.isJwksUnavailable(new IllegalArgumentException("bad signature")))
                .isFalse();
    }

    /** Mirrors the Spring Security failure type the production check recognizes by class name. */
    private static final class RemoteKeySourceException extends RuntimeException {
        private RemoteKeySourceException() {
            super("could not retrieve remote JWK set");
        }
    }
}
