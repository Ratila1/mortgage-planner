package dev.nosurprise.auth.service;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * RS256 key material for access tokens. The active key signs and is published in JWKS together
 * with previous public keys (rotation: publish the new key, then switch). Loading is fail-fast:
 * an unreadable or invalid key stops the service instead of silently issuing unusable tokens.
 */
@Component
public class JwtKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyProvider.class);
    private static final String PRIVATE_FILE = "private.pem";
    private static final String PUBLIC_FILE = "public.pem";

    private final RSAKey active;
    private final String jwksJson;

    public JwtKeyProvider(JwtProperties properties) {
        this.active = loadActive(properties);
        List<JWK> published = new ArrayList<>();
        published.add(active.toPublicJWK());
        published.addAll(loadPrevious(properties));
        this.jwksJson = new JWKSet(published).toString();
    }

    public RSAKey activeKey() {
        return active;
    }

    public String activeKid() {
        return active.getKeyID();
    }

    public String jwksJson() {
        return jwksJson;
    }

    private static RSAKey loadActive(JwtProperties properties) {
        try {
            if (properties.privateKeyFile() != null && !properties.privateKeyFile().isBlank()) {
                RSAPrivateKey privateKey = readPrivateKey(Path.of(properties.privateKeyFile()));
                RSAPublicKey publicKey = properties.publicKeyFile() != null && !properties.publicKeyFile().isBlank()
                        ? readPublicKey(Path.of(properties.publicKeyFile()))
                        : derivePublicKey(privateKey);
                return buildKey(publicKey, privateKey);
            }
            Path keyDir = Path.of(properties.keyDir());
            Path privatePath = keyDir.resolve(PRIVATE_FILE);
            Path publicPath = keyDir.resolve(PUBLIC_FILE);
            if (Files.exists(privatePath)) {
                RSAPrivateKey privateKey = readPrivateKey(privatePath);
                RSAPublicKey publicKey = Files.exists(publicPath) ? readPublicKey(publicPath)
                        : derivePublicKey(privateKey);
                return buildKey(publicKey, privateKey);
            }
            if (!properties.allowGeneratedKeys()) {
                throw new IllegalStateException("RSA key files are missing in " + keyDir
                        + " and generated keys are disabled (app.jwt.allow-generated-keys=false)");
            }
            return generateAndStore(keyDir, privatePath, publicPath);
        } catch (IOException ex) {
            throw new IllegalStateException("JWT key could not be read", ex);
        }
    }

    private static RSAKey generateAndStore(Path keyDir, Path privatePath, Path publicPath) throws IOException {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            Files.createDirectories(keyDir);
            Files.writeString(privatePath, toPem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            securePermissions(privatePath);
            Files.writeString(publicPath, toPem("PUBLIC KEY", pair.getPublic().getEncoded()));
            log.info("generated a new RS256 key pair in {}", keyDir);
            return buildKey((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("RSA is unavailable", ex);
        }
    }

    private static void securePermissions(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ex) {
            // Non-POSIX file system (Windows dev): permissions are inherited from the directory.
            log.debug("could not restrict permissions on {}", path, ex);
        }
    }

    private static List<JWK> loadPrevious(JwtProperties properties) {
        List<JWK> keys = new ArrayList<>();
        List<String> files = properties.previousPublicKeyFiles();
        if (files == null || files.isEmpty()) {
            return keys;
        }
        for (String file : files) {
            if (file == null || file.isBlank()) {
                continue;
            }
            try {
                RSAPublicKey publicKey = readPublicKey(Path.of(file));
                keys.add(buildKey(publicKey, null).toPublicJWK());
            } catch (IOException ex) {
                throw new IllegalStateException("previous JWT public key could not be read: " + file, ex);
            }
        }
        return keys;
    }

    private static RSAKey buildKey(RSAPublicKey publicKey, RSAPrivateKey privateKey) {
        String kid = kid(publicKey);
        RSAKey.Builder builder = new RSAKey.Builder(publicKey).keyID(kid);
        if (privateKey != null) {
            builder.privateKey(privateKey);
        }
        return builder.build();
    }

    /** kid = first 16 characters of base64url(SHA-256(DER public key)). */
    static String kid(RSAPublicKey publicKey) {
        byte[] hash = sha256(publicKey.getEncoded());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash).substring(0, 16);
    }

    private static byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static RSAPrivateKey readPrivateKey(Path path) throws IOException {
        String pem = Files.readString(path, StandardCharsets.UTF_8);
        byte[] der = decodePem(pem, "PRIVATE KEY");
        try {
            return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception ex) {
            throw new IllegalStateException("invalid RSA private key: " + path, ex);
        }
    }

    private static RSAPublicKey readPublicKey(Path path) throws IOException {
        String pem = Files.readString(path, StandardCharsets.UTF_8);
        byte[] der = decodePem(pem, "PUBLIC KEY");
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception ex) {
            throw new IllegalStateException("invalid RSA public key: " + path, ex);
        }
    }

    private static RSAPublicKey derivePublicKey(RSAPrivateKey privateKey) {
        try {
            java.security.interfaces.RSAPrivateCrtKey crt = (java.security.interfaces.RSAPrivateCrtKey) privateKey;
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                    new java.security.spec.RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
        } catch (Exception ex) {
            throw new IllegalStateException("public key could not be derived from the private key", ex);
        }
    }

    private static String toPem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }

    private static byte[] decodePem(String pem, String type) {
        String body = pem
                .replace("-----BEGIN " + type + "-----", "")
                .replace("-----END " + type + "-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
