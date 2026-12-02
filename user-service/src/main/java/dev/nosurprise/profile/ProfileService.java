package dev.nosurprise.profile;

import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.profile.event.PhoneChangedEvent;
import dev.nosurprise.profile.event.UserPhoneChangedMessage;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Customer profile and phone verification state. A profile is created lazily on first save.
 * user.phone.changed is published both when the phone changes in the profile and when it is
 * confirmed by SMS.
 */
@Service
public class ProfileService {

    private final CustomerProfileRepository repository;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final OutboxPublisher outbox;
    private final PhoneNormalizer phoneNormalizer;

    public ProfileService(CustomerProfileRepository repository, Clock clock, ApplicationEventPublisher events,
                          OutboxPublisher outbox, PhoneNormalizer phoneNormalizer) {
        this.repository = repository;
        this.clock = clock;
        this.events = events;
        this.outbox = outbox;
        this.phoneNormalizer = phoneNormalizer;
    }

    @Transactional(readOnly = true)
    public Optional<ProfileView> findProfile(UUID userId) {
        return repository.findById(userId).map(ProfileView::from);
    }

    @Transactional(readOnly = true)
    public List<ProfileView> findProfiles(Collection<UUID> userIds) {
        return repository.findAllById(userIds).stream().map(ProfileView::from).toList();
    }

    @Transactional(readOnly = true)
    public Optional<UUID> findUserIdByPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return Optional.empty();
        }
        List<CustomerProfile> profiles = repository.findAllByPhone(phone.trim());
        // The phone column is not unique. Never bind to an arbitrary account when it is shared.
        if (profiles.size() > 1) {
            throw new AmbiguousPhoneException(phone.trim());
        }
        return profiles.stream().findFirst().map(CustomerProfile::getUserId);
    }

    /**
     * Creates or updates the profile. Called from the personal cabinet and from loan submission
     * (hence REQUIRED, not a separate transaction).
     */
    @Transactional
    public ProfileView saveProfile(UUID userId, ProfileData data) {
        // Храним телефон только в каноническом E.164: иначе поиск по номеру (Telegram/SMS) может
        // не найти профиль из-за иной записи того же номера.
        ProfileData normalized = new ProfileData(data.lastName(), data.firstName(), data.middleName(),
                phoneNormalizer.toE164(data.phone()), data.monthlyIncome(), data.birthDate(), data.sex(),
                data.country(), data.city());
        CustomerProfile profile = repository.findById(userId)
                .orElseGet(() -> new CustomerProfile(userId, clock.instant()));
        String previousPhone = profile.getPhone();
        profile.apply(normalized, clock.instant());
        ProfileView saved = ProfileView.from(repository.save(profile));
        if (!Objects.equals(previousPhone, normalized.phone())) {
            events.publishEvent(new PhoneChangedEvent(userId, previousPhone, normalized.phone()));
            outbox.publish("user.phone.changed", "user", userId,
                    new UserPhoneChangedMessage(UUID.randomUUID(), clock.instant(), userId,
                            previousPhone, normalized.phone()));
        }
        return saved;
    }

    /** Fully filled profile or ProfileIncompleteException. */
    @Transactional(readOnly = true)
    public ProfileView requireCompleteProfile(UUID userId) {
        return findProfile(userId).orElseThrow(ProfileIncompleteException::new);
    }

    @Transactional
    public void markPhoneVerified(UUID userId, String phone) {
        CustomerProfile profile = repository.findById(userId).orElseThrow(ProfileIncompleteException::new);
        // The number could change while the code was in flight: only the number the code was sent to
        // may be confirmed.
        if (!phone.equals(profile.getPhone())) {
            throw new dev.nosurprise.common.otp.CodeInvalidException("phone has changed since the code was sent");
        }
        profile.markPhoneVerified(clock.instant());
        repository.save(profile);
        outbox.publish("user.phone.changed", "user", userId,
                new UserPhoneChangedMessage(UUID.randomUUID(), clock.instant(), userId, phone, phone));
    }
}
