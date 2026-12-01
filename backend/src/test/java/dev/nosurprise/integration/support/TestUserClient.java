package dev.nosurprise.integration.support;

import dev.nosurprise.common.account.KycRequiredException;
import dev.nosurprise.common.account.ProfileIncompleteException;
import dev.nosurprise.common.account.UserBlockedException;
import dev.nosurprise.common.kyc.KycContent;
import dev.nosurprise.common.kyc.KycMetadata;
import dev.nosurprise.common.kyc.KycNotFoundException;
import dev.nosurprise.common.profile.ProfileData;
import dev.nosurprise.common.profile.ProfileView;
import dev.nosurprise.userclient.UserClient;
import dev.nosurprise.userclient.UserClientProperties;
import dev.nosurprise.userclient.dto.EmailDto;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory User service for integration tests. Core no longer owns users, profiles or KYC and
 * reaches them only through {@link UserClient}; this fake replaces the removed
 * {@code /api/auth/**} and {@code /api/me/**} endpoints so the loan/mortgage/scenario scenarios
 * still exercise real core code (controllers, transactions, outbox) against stub account data.
 * <p>
 * State is reset before every test by {@link AbstractIntegrationTest}; helpers on this class let a
 * test fill a profile, verify a phone, upload/purge a passport or block an account instead of
 * calling a moved HTTP endpoint.
 */
public class TestUserClient extends UserClient {

    private record Kyc(UUID userId, UUID documentId, KycMetadata metadata, byte[] content) {
        Kyc withPurgedContent() {
            return new Kyc(userId, documentId, new KycMetadata(documentId, metadata.contentType(),
                    metadata.sizeBytes(), metadata.sha256(), metadata.uploadedAt(), false), null);
        }
    }

    private final Map<UUID, String> emails = new ConcurrentHashMap<>();
    private final Map<String, UUID> idsByEmail = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> emailVerified = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> blocked = new ConcurrentHashMap<>();
    private final Map<UUID, ProfileView> profiles = new ConcurrentHashMap<>();
    private final Map<UUID, Kyc> passportsByDocument = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> latestDocumentByUser = new ConcurrentHashMap<>();

    public TestUserClient() {
        // The fake never calls HTTP; the real constructor only reads properties.retry().
        super(null, null, null, new UserClientProperties(null, null, null, null, null, null, 0, 0, null));
    }

    // --- test helpers: replace calls to the moved auth/user endpoints ---

    public UUID register(String email) {
        UUID id = UUID.randomUUID();
        emails.put(id, email);
        idsByEmail.put(email.toLowerCase(Locale.ROOT), id);
        emailVerified.put(id, false);
        blocked.put(id, false);
        return id;
    }

    public Optional<UUID> findByEmail(String email) {
        return Optional.ofNullable(idsByEmail.get(email.toLowerCase(Locale.ROOT)));
    }

    public void markEmailVerified(UUID userId) {
        emailVerified.put(userId, true);
    }

    public void block(UUID userId) {
        blocked.put(userId, true);
    }

    public void markPhoneVerified(UUID userId) {
        ProfileView profile = profiles.get(userId);
        if (profile == null) {
            throw new ProfileIncompleteException();
        }
        profiles.put(userId, withPhoneVerified(profile, true));
    }

    /** Replacement for POST /api/me/kyc/passport: stores content and returns its metadata. */
    public KycMetadata uploadPassport(UUID userId, byte[] content) {
        UUID documentId = UUID.randomUUID();
        KycMetadata metadata = new KycMetadata(documentId, contentType(content), content.length,
                sha256(content), Instant.now(), true);
        passportsByDocument.put(documentId, new Kyc(userId, documentId, metadata, content.clone()));
        latestDocumentByUser.put(userId, documentId);
        return metadata;
    }

    public void reset() {
        emails.clear();
        idsByEmail.clear();
        emailVerified.clear();
        blocked.clear();
        profiles.clear();
        passportsByDocument.clear();
        latestDocumentByUser.clear();
    }

    // --- UserClient ---

    @Override
    public void assertNotBlocked(UUID userId) {
        if (!emails.containsKey(userId) || Boolean.TRUE.equals(blocked.get(userId))) {
            throw new UserBlockedException();
        }
    }

    @Override
    public Optional<ProfileView> profile(UUID userId) {
        return Optional.ofNullable(profiles.get(userId));
    }

    @Override
    public ProfileView requireProfile(UUID userId) {
        return profile(userId).orElseThrow(ProfileIncompleteException::new);
    }

    /** Mirrors the User service: a changed phone loses its verification. */
    @Override
    public ProfileView saveProfile(UUID userId, ProfileData data) {
        ProfileView existing = profiles.get(userId);
        boolean phoneVerified = existing != null && existing.phoneVerified()
                && Objects.equals(existing.phone(), data.phone());
        long version = existing == null || existing.version() == null ? 0L : existing.version() + 1;
        ProfileView saved = new ProfileView(userId, data.lastName(), data.firstName(), data.middleName(),
                data.phone(), phoneVerified, data.monthlyIncome(), data.birthDate(), data.sex(),
                data.country(), data.city(), Instant.now(), version);
        profiles.put(userId, saved);
        return saved;
    }

    @Override
    public Optional<KycMetadata> latestKyc(UUID userId) {
        UUID documentId = latestDocumentByUser.get(userId);
        return documentId == null ? Optional.empty()
                : Optional.ofNullable(passportsByDocument.get(documentId)).map(Kyc::metadata);
    }

    @Override
    public KycMetadata requireUsablePassport(UUID userId) {
        return latestKyc(userId).filter(KycMetadata::contentAvailable)
                .orElseThrow(KycRequiredException::new);
    }

    @Override
    public KycContent loadKyc(UUID userId, UUID documentId) {
        Kyc kyc = passportsByDocument.get(documentId);
        if (kyc == null || kyc.content() == null || !kyc.userId().equals(userId)) {
            throw new KycNotFoundException();
        }
        return new KycContent(kyc.content().clone(), kyc.metadata().contentType());
    }

    @Override
    public Optional<EmailDto> email(UUID userId) {
        String email = emails.get(userId);
        if (email == null) {
            return Optional.empty();
        }
        return Optional.of(new EmailDto(email, Boolean.TRUE.equals(emailVerified.get(userId))));
    }

    @Override
    public void purgeKyc(Collection<UUID> documentIds) {
        for (UUID documentId : documentIds) {
            Kyc kyc = passportsByDocument.get(documentId);
            if (kyc != null) {
                passportsByDocument.put(documentId, kyc.withPurgedContent());
            }
        }
    }

    private static ProfileView withPhoneVerified(ProfileView profile, boolean verified) {
        return new ProfileView(profile.userId(), profile.lastName(), profile.firstName(), profile.middleName(),
                profile.phone(), verified, profile.monthlyIncome(), profile.birthDate(), profile.sex(),
                profile.country(), profile.city(), Instant.now(), profile.version());
    }

    private static String contentType(byte[] content) {
        boolean png = content.length >= 4 && content[0] == (byte) 0x89 && content[1] == 'P'
                && content[2] == 'N' && content[3] == 'G';
        return png ? "image/png" : "application/octet-stream";
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
