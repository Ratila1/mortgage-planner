package dev.nosurprise.profile;

import dev.nosurprise.common.otp.OtpCooldown;
import dev.nosurprise.common.outbox.OutboxMessage;
import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.profile.event.PhoneVerificationRequestedMessage;
import dev.nosurprise.smsclient.SmsClient;
import dev.nosurprise.smsclient.dto.SmsResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PhoneVerificationServiceTest {

    private static final UUID USER_ID = UUID.fromString("cfd89fee-76cd-4171-98fc-c6a957ebc279");
    private static final UUID SMS_ID = UUID.fromString("710fb5b9-d903-4663-acb7-9dd65e951854");
    private static final Instant NOW = Instant.parse("2026-12-02T11:22:49Z");

    private final ProfileService profileService = mock(ProfileService.class);
    private final SmsClient smsClient = mock(SmsClient.class);
    private final OtpCooldown cooldown = mock(OtpCooldown.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final OutboxPublisher outbox = mock(OutboxPublisher.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private PhoneVerificationService service;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
        service = new PhoneVerificationService(profileService, smsClient, cooldown, redis, outbox,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void requestCodePublishesSmsIdForTelegramDelivery() {
        when(profileService.requireCompleteProfile(USER_ID)).thenReturn(new ProfileView(
                USER_ID, null, null, null, "+375259973595", false,
                null, null, null, null, null, NOW, 0L));
        when(smsClient.createSms(org.mockito.ArgumentMatchers.anyString(), eq("+375259973595")))
                .thenReturn(SmsResponse.builder().id(SMS_ID).build());

        service.requestCode(USER_ID);

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(OutboxMessage.class);
        verify(outbox).publish(eq("verification.requested"), eq("phone-verification"),
                org.mockito.ArgumentMatchers.any(UUID.class), eventCaptor.capture());
        var event = (PhoneVerificationRequestedMessage) eventCaptor.getValue();
        assertEquals(USER_ID, event.userId());
        assertEquals(SMS_ID, event.smsId());
        assertEquals("PHONE_VERIFICATION", event.operationType());
        assertEquals(USER_ID.toString(), event.operationRef());
        assertEquals(5, event.ttlMinutes());
    }
}
