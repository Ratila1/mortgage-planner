package dev.nosurprise.integration.support;

import dev.nosurprise.common.account.KycRequiredException;
import dev.nosurprise.common.account.UserBlockedException;
import dev.nosurprise.common.kyc.KycMetadata;
import dev.nosurprise.common.profile.ProfileData;
import dev.nosurprise.common.profile.ProfileView;
import dev.nosurprise.common.profile.Sex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Contract of the in-memory User service used by every loan integration test. A defect here would
 * silently invalidate them (they cannot run without Docker locally), so its observable rules are
 * pinned: phone verification is lost on a phone change, KYC content disappears on purge, a blocked
 * or unknown account cannot act.
 */
class TestUserClientTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2};

    private final TestUserClient users = new TestUserClient();
    private UUID userId;

    @BeforeEach
    void registerUser() {
        userId = users.register("user@nosurprise.test");
    }

    @Test
    @DisplayName("saveProfile + markPhoneVerified: профиль и подтверждение телефона видны через requireProfile")
    void profileAndPhoneVerification() {
        users.saveProfile(userId, profile("+375291234567"));
        users.markPhoneVerified(userId);

        ProfileView profile = users.requireProfile(userId);

        assertThat(profile.phone()).isEqualTo("+375291234567");
        assertThat(profile.phoneVerified()).isTrue();
    }

    @Test
    @DisplayName("смена номера сбрасывает подтверждение, тот же номер сохраняет")
    void phoneChangeResetsVerification() {
        users.saveProfile(userId, profile("+375291234567"));
        users.markPhoneVerified(userId);

        assertThat(users.saveProfile(userId, profile("+375291234567")).phoneVerified()).isTrue();
        assertThat(users.saveProfile(userId, profile("+375291111111")).phoneVerified()).isFalse();
    }

    @Test
    @DisplayName("uploadPassport → usable; purgeKyc убирает содержимое, но оставляет метаданные")
    void passportLifecycle() {
        KycMetadata uploaded = users.uploadPassport(userId, PNG);

        assertThat(users.requireUsablePassport(userId).id()).isEqualTo(uploaded.id());
        assertThat(users.loadKyc(userId, uploaded.id()).bytes()).isEqualTo(PNG);

        users.purgeKyc(List.of(uploaded.id()));

        assertThat(users.latestKyc(userId)).hasValueSatisfying(
                metadata -> assertThat(metadata.contentAvailable()).isFalse());
        assertThatThrownBy(() -> users.requireUsablePassport(userId))
                .isInstanceOf(KycRequiredException.class);
    }

    @Test
    @DisplayName("блокировка и неизвестный пользователь не проходят assertNotBlocked")
    void blockedAndUnknownUsersCannotAct() {
        users.assertNotBlocked(userId);

        users.block(userId);
        assertThatThrownBy(() -> users.assertNotBlocked(userId)).isInstanceOf(UserBlockedException.class);
        assertThatThrownBy(() -> users.assertNotBlocked(UUID.randomUUID()))
                .isInstanceOf(UserBlockedException.class);
    }

    @Test
    @DisplayName("email возвращает адрес и факт подтверждения")
    void emailComesWithVerificationFlag() {
        users.markEmailVerified(userId);

        assertThat(users.email(userId)).hasValueSatisfying(email -> {
            assertThat(email.email()).isEqualTo("user@nosurprise.test");
            assertThat(email.emailVerified()).isTrue();
        });
        assertThat(users.email(UUID.randomUUID())).isEmpty();
    }

    private static ProfileData profile(String phone) {
        return new ProfileData("Иванов", "Иван", null, phone, new BigDecimal("2000.00"),
                LocalDate.of(1990, 5, 10), Sex.MALE, "BY", "Минск");
    }
}
