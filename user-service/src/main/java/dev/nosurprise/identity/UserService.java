package dev.nosurprise.identity;

import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.identity.event.UserBlockedMessage;
import dev.nosurprise.identity.event.UserRolesChangedMessage;
import dev.nosurprise.identity.event.UserUnblockedMessage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Accounts owner. Passwords never leave this service: bcrypt hashing and verification happen here,
 * the raw password arrives only through the internal API. Domain events are written to the outbox
 * in the same transaction as the data change.
 */
@Service
public class UserService {

    /** Cost of a bcrypt comparison for unknown emails: keeps login timing independent of account existence. */
    private static final String DUMMY_BCRYPT_HASH =
            "{bcrypt}$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5B0S1M0VjUYfKjP0Ff5XyXq0eS0XW";

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final OutboxPublisher outbox;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public UserService(UserRepository repository, PasswordEncoder passwordEncoder, OutboxPublisher outbox,
                       Clock clock, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.outbox = outbox;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Result of a local registration attempt: existing email yields the existing account, created=false. */
    public record LocalUser(UserEntity user, boolean created) {
    }

    /**
     * Local registration: bcrypt always runs before the existence check so response time does not
     * reveal whether the email is registered. The unique constraint resolves a concurrent duplicate:
     * the loser re-reads the winner's row and reports created=false.
     */
    public LocalUser createLocalUser(String email, String rawPassword) {
        String normalized = normalize(email);
        String passwordHash = passwordEncoder.encode(rawPassword);
        Optional<UserEntity> existing = repository.findByEmail(normalized);
        if (existing.isPresent()) {
            return new LocalUser(existing.get(), false);
        }
        UserEntity entity = new UserEntity(null, normalized, passwordHash, false, Provider.LOCAL, null,
                clock.instant(), Set.of(Role.USER));
        try {
            UserEntity saved = transactionTemplate.execute(status -> repository.saveAndFlush(entity));
            return new LocalUser(saved, true);
        } catch (DataIntegrityViolationException race) {
            return new LocalUser(repository.findByEmail(normalized)
                    .orElseThrow(AccountNotFoundException::new), false);
        }
    }

    /**
     * Credential check used by Auth on login. The same error is returned for an unknown email,
     * an OAuth account without a password and a wrong password; bcrypt runs in all cases.
     */
    @Transactional(readOnly = true)
    public UserEntity verifyCredentials(String email, String rawPassword) {
        Optional<UserEntity> user = repository.findByEmail(normalize(email));
        if (user.isEmpty() || user.get().getPasswordHash() == null) {
            passwordEncoder.matches(rawPassword, DUMMY_BCRYPT_HASH);
            throw new InvalidCredentialsException();
        }
        if (!passwordEncoder.matches(rawPassword, user.get().getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return user.get();
    }

    @Transactional(readOnly = true)
    public Optional<UserEntity> findByEmail(String email) {
        return repository.findByEmail(normalize(email));
    }

    @Transactional(readOnly = true)
    public Optional<UserEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Transactional(readOnly = true)
    public List<UserEntity> findAllByIds(Collection<UUID> ids) {
        return repository.findAllById(ids);
    }

    /** Idempotent: a repeated confirmation is safe. 404 when the account disappeared. */
    @Transactional
    public void markEmailVerified(UUID userId) {
        UserEntity user = repository.findById(userId).orElseThrow(AccountNotFoundException::new);
        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
            repository.save(user);
        }
    }

    @Transactional(readOnly = true)
    public UserStatus status(UUID userId) {
        UserEntity user = repository.findById(userId).orElseThrow(AccountNotFoundException::new);
        return new UserStatus(user.isEmailVerified(), user.isBlocked());
    }

    @Transactional(readOnly = true)
    public EmailInfo email(UUID userId) {
        UserEntity user = repository.findById(userId).orElseThrow(AccountNotFoundException::new);
        return new EmailInfo(user.getEmail(), user.isEmailVerified());
    }

    @Transactional(readOnly = true)
    public List<EmailInfo> emails(Collection<UUID> ids) {
        return repository.findAllById(ids).stream()
                .map(user -> new EmailInfo(user.getEmail(), user.isEmailVerified()))
                .toList();
    }

    /**
     * OAuth provisioning: find by email, otherwise create; link the provider only when it is not
     * already bound to another OAuth provider. password_hash is never overwritten.
     */
    @Transactional
    public UserEntity provisionOAuthUser(String email, Provider provider, String providerId,
                                         boolean providerEmailVerified) {
        String normalized = normalize(email);
        Optional<UserEntity> existing = repository.findByEmail(normalized);
        if (existing.isPresent()) {
            UserEntity user = existing.get();
            if (user.isEmailVerified() || providerEmailVerified) {
                user.setEmailVerified(true);
            }
            boolean canLink = user.getProvider() == null
                    || user.getProvider() == Provider.LOCAL
                    || user.getProvider() == provider;
            if (canLink) {
                user.setProvider(provider);
                user.setProviderId(providerId);
            }
            return repository.save(user);
        }
        UserEntity user = new UserEntity(null, normalized, null, providerEmailVerified, provider, providerId,
                clock.instant(), Set.of(Role.USER));
        return repository.save(user);
    }

    /** First ADMIN bootstrap: verified LOCAL account with a bcrypt password. */
    @Transactional
    public UserEntity createAdminUser(String email, String rawPassword) {
        UserEntity user = new UserEntity(null, normalize(email), passwordEncoder.encode(rawPassword), true,
                Provider.LOCAL, null, clock.instant(), Set.of(Role.ADMIN));
        return repository.save(user);
    }

    /** Adds ADMIN when missing (no password/provider rewrite) and publishes user.roles.changed when added. */
    @Transactional
    public UserEntity ensureAdminRole(UserEntity user) {
        if (user.getRoles().contains(Role.ADMIN)) {
            return user;
        }
        user.addRole(Role.ADMIN);
        UserEntity saved = repository.save(user);
        publishRolesChanged(saved);
        return saved;
    }

    /** Unknown user counts as blocked: acting on their behalf must not be possible. */
    @Transactional(readOnly = true)
    public boolean isBlocked(UUID userId) {
        return repository.findBlockedById(userId).orElse(true);
    }

    @Transactional(readOnly = true)
    public void assertNotBlocked(UUID userId) {
        if (isBlocked(userId)) {
            throw new UserBlockedException();
        }
    }

    /**
     * Blocking is idempotent. The event is published on every call so a lost event can be re-driven
     * by repeating the admin action; Auth de-duplicates by eventId.
     */
    @Transactional
    public void block(UUID userId, UUID adminId) {
        if (userId.equals(adminId)) {
            throw new SelfBlockForbiddenException();
        }
        UserEntity user = repository.findById(userId).orElseThrow(AccountNotFoundException::new);
        if (!user.isBlocked()) {
            user.setBlocked(true);
            repository.save(user);
        }
        outbox.publish("user.blocked", "user", userId,
                new UserBlockedMessage(UUID.randomUUID(), clock.instant(), userId));
    }

    @Transactional
    public void unblock(UUID userId) {
        UserEntity user = repository.findById(userId).orElseThrow(AccountNotFoundException::new);
        if (user.isBlocked()) {
            user.setBlocked(false);
            repository.save(user);
        }
        outbox.publish("user.unblocked", "user", userId,
                new UserUnblockedMessage(UUID.randomUUID(), clock.instant(), userId));
    }

    private void publishRolesChanged(UserEntity user) {
        outbox.publish("user.roles.changed", "user", user.getId(),
                new UserRolesChangedMessage(UUID.randomUUID(), clock.instant(), user.getId(),
                        user.getRoles().stream().map(Role::name).sorted().toList()));
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public record UserStatus(boolean emailVerified, boolean blocked) {
    }

    public record EmailInfo(String email, boolean emailVerified) {
    }
}
