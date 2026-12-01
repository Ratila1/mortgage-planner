package dev.nosurprise.auth.service;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Key lifecycle: the first start generates and persists an RSA pair, every restart reloads the same
 * key (stable kid, so already-issued tokens stay verifiable), and JWKS publishes public material
 * only. Missing keys with generation disabled must stop the service instead of signing unusably.
 */
class JwtKeyProviderTest {

    @TempDir
    private Path keyDir;

    @Test
    void generatedKeyPairIsPersistedAndReloadedWithTheSameKid() {
        JwtKeyProvider first = new JwtKeyProvider(properties(keyDir));

        assertThat(keyDir.resolve("private.pem")).exists();
        assertThat(keyDir.resolve("public.pem")).exists();

        JwtKeyProvider reloaded = new JwtKeyProvider(properties(keyDir));

        assertThat(reloaded.activeKid()).isEqualTo(first.activeKid());
        assertThat(reloaded.activeKey().getModulus()).isEqualTo(first.activeKey().getModulus());
    }

    @Test
    void jwksContainsTheActiveKidAndNoPrivateMaterial() throws Exception {
        JwtKeyProvider provider = new JwtKeyProvider(properties(keyDir));

        String jwks = provider.jwksJson();

        assertThat(jwks).contains(provider.activeKid());
        assertThat(jwks).doesNotContain("\"d\"");
        JWKSet published = JWKSet.parse(jwks);
        assertThat(published.getKeys()).hasSize(1);
        JWK key = published.getKeys().get(0);
        assertThat(key.isPrivate()).isFalse();
        assertThat(key.getKeyType()).isEqualTo(KeyType.RSA);
        assertThat(key.getKeyID()).isEqualTo(provider.activeKid());
    }

    @Test
    void previousPublicKeysStayPublishedDuringRotation() throws Exception {
        JwtKeyProvider oldKey = new JwtKeyProvider(properties(keyDir.resolve("old")));
        JwtKeyProvider activeKey = new JwtKeyProvider(properties(keyDir.resolve("active"),
                List.of(keyDir.resolve("old").resolve("public.pem").toString())));

        JWKSet published = JWKSet.parse(activeKey.jwksJson());

        assertThat(published.getKeys()).extracting(JWK::getKeyID)
                .containsExactlyInAnyOrder(activeKey.activeKid(), oldKey.activeKid());
        assertThat(published.getKeys()).allSatisfy(key -> assertThat(key.isPrivate()).isFalse());
    }

    @Test
    void missingKeysWithGenerationDisabledFailFast() {
        Path missing = keyDir.resolve("missing");
        JwtProperties disabled = new JwtProperties(missing.toString(), null, null, List.of(),
                "nosurprise-auth-test", "nosurprise-api-test", Duration.ofMinutes(15), Duration.ofDays(30), false);

        assertThatThrownBy(() -> new JwtKeyProvider(disabled))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("generated keys are disabled");
        assertThat(missing).doesNotExist();
    }

    private static JwtProperties properties(Path directory) {
        return properties(directory, List.of());
    }

    private static JwtProperties properties(Path directory, List<String> previousPublicKeys) {
        return new JwtProperties(directory.toString(), null, null, previousPublicKeys,
                "nosurprise-auth-test", "nosurprise-api-test", Duration.ofMinutes(15), Duration.ofDays(30), true);
    }
}
