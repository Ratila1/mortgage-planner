package dev.nosurprise.kyc;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Passport photo (KYC): upload, metadata, internal content access and content purge by retention.
 * Upload is a separate request with its own transaction; a loan application only references an
 * already stored document.
 */
@Service
public class KycService {

    private final KycDocumentRepository repository;
    private final KycProperties properties;
    private final Clock clock;

    public KycService(KycDocumentRepository repository, KycProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public KycMetadata uploadPassport(UUID userId, byte[] content) {
        String contentType = KycFileValidator.detectContentType(content, properties.maxFileSize().toBytes());
        KycDocument document = new KycDocument(userId, content, contentType, sha256(content), clock.instant());
        repository.save(document);
        return repository.findMetadataById(document.getId()).orElseThrow();
    }

    /** Latest uploaded photo of the user (its content may already be purged — see contentAvailable). */
    @Transactional(readOnly = true)
    public Optional<KycMetadata> latestPassport(UUID userId) {
        return repository.findMetadataByUser(userId, PageRequest.of(0, 1)).stream().findFirst();
    }

    /** Latest document for an application: 404 KYC_NOT_FOUND when there is none. */
    @Transactional(readOnly = true)
    public KycMetadata requireLatestPassport(UUID userId) {
        return latestPassport(userId).orElseThrow(KycNotFoundException::new);
    }

    /** A photo a new application may reference: latest and not purged, otherwise KYC_REQUIRED. */
    @Transactional(readOnly = true)
    public KycMetadata requireUsablePassport(UUID userId) {
        return latestPassport(userId).filter(KycMetadata::contentAvailable).orElseThrow(KycRequiredException::new);
    }

    @Transactional(readOnly = true)
    public KycMetadata metadata(UUID documentId) {
        return repository.findMetadataById(documentId).orElseThrow(KycNotFoundException::new);
    }

    /**
     * Content for an admin view or a contract snapshot. The owner check prevents reading another
     * user's document by id; the audit log of the view (adminId + IP) is written by loan service.
     */
    @Transactional(readOnly = true)
    public KycDocumentContent loadContent(UUID userId, UUID documentId) {
        KycMetadata metadata = repository.findMetadataById(documentId).orElseThrow(KycNotFoundException::new);
        if (!metadata.userId().equals(userId) || !metadata.contentAvailable()) {
            throw new KycNotFoundException();
        }
        KycDocument document = repository.findById(documentId).orElseThrow(KycNotFoundException::new);
        if (document.getContent() == null) {
            throw new KycNotFoundException();
        }
        return new KycDocumentContent(metadata, document.getContent());
    }

    /** Purges content of the documents (metadata remains). Which documents — decided by loan service. */
    @Transactional
    public int purgeContent(Collection<UUID> documentIds) {
        if (documentIds.isEmpty()) {
            return 0;
        }
        return repository.purgeContent(documentIds, clock.instant());
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
