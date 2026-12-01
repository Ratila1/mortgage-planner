package dev.nosurprise.loan.signing;

import dev.nosurprise.loan.client.CodeInvalidException;
import dev.nosurprise.loan.client.CustomerClient;
import dev.nosurprise.loan.client.CustomerProfile;
import dev.nosurprise.loan.client.SmsClient;
import dev.nosurprise.loan.client.SmsResponse;
import dev.nosurprise.loan.client.UserClient;
import dev.nosurprise.loan.client.VerifyResponse;
import dev.nosurprise.loan.application.InvalidStatusTransitionException;
import dev.nosurprise.loan.application.LoanApplication;
import dev.nosurprise.loan.application.LoanApplicationEvent;
import dev.nosurprise.loan.application.LoanApplicationRepository;
import dev.nosurprise.loan.application.LoanEventRecorder;
import dev.nosurprise.loan.application.LoanEventType;
import dev.nosurprise.loan.application.LoanIncidentRecorder;
import dev.nosurprise.loan.application.LoanRoutingKeys;
import dev.nosurprise.loan.application.LoanStatus;
import dev.nosurprise.loan.application.OfferExpiredException;
import dev.nosurprise.loan.contract.DocumentNotFoundException;
import dev.nosurprise.loan.contract.LoanDocument;
import dev.nosurprise.loan.contract.LoanDocumentRepository;
import dev.nosurprise.loan.signing.LoanSignatureRepository;
import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.common.outbox.ProcessedEvents;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class SigningService {

    static final String AUTO_SIGN_CONSUMER = "loan.sign-auto";
    static final String SMS_ID_PREFIX = "sign-sms-id:";
    static final String SMS_SHA_PREFIX = "sign-sms-sha:";
    static final String COOLDOWN_KEY_PREFIX = "sign-otp:cooldown:";
    private static final Duration BINDING_TTL = Duration.ofMinutes(5);

    private final LoanApplicationRepository repository;
    private final LoanDocumentRepository documents;
    private final LoanSignatureRepository signatures;
    private final CustomerClient customers;
    private final UserClient users;
    private final SmsClient smsClient;
    private final LoanEventRecorder recorder;
    private final LoanIncidentRecorder incidents;
    private final OutboxPublisher outbox;
    private final ProcessedEvents processed;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final StringRedisTemplate redisTemplate;

    public SigningService(LoanApplicationRepository repository, LoanDocumentRepository documents,
                          LoanSignatureRepository signatures, CustomerClient customers, UserClient users,
                          SmsClient smsClient, LoanEventRecorder recorder, LoanIncidentRecorder incidents,
                          OutboxPublisher outbox, ProcessedEvents processed, PlatformTransactionManager transactionManager,
                          Clock clock, StringRedisTemplate redisTemplate) {
        this.repository = repository;
        this.documents = documents;
        this.signatures = signatures;
        this.customers = customers;
        this.users = users;
        this.smsClient = smsClient;
        this.recorder = recorder;
        this.incidents = incidents;
        this.outbox = outbox;
        this.processed = processed;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.redisTemplate = redisTemplate;
    }

    public UUID requestCode(UUID userId, UUID applicationId) {
        users.assertNotBlocked(userId.toString());
        LoanApplication application = signable(userId, applicationId);
        LoanDocument contract = contractOf(applicationId);
        CustomerProfile profile = findProfile(userId);
        if (profile == null || !profile.phoneVerified()) {
            incidents.record(applicationId, LoanEventType.SIGN_BLOCKED_PHONE_NOT_VERIFIED, userId, null);
            throw new CodeInvalidException("phone not verified");
        }

        String cooldownKey = COOLDOWN_KEY_PREFIX + userId;
        cooldownTryAcquire(cooldownKey);

        String idempotencyKey = "signing:" + applicationId + ":" + UUID.randomUUID();
        UUID smsId;
        try {
            SmsResponse response = smsClient.createSms(idempotencyKey, profile.phone());
            smsId = response.id();

            redisTemplate.opsForValue().set(SMS_ID_PREFIX + applicationId, smsId.toString(), BINDING_TTL);
            redisTemplate.opsForValue().set(SMS_SHA_PREFIX + applicationId, contract.getSha256(), BINDING_TTL);

            incidents.record(applicationId, LoanEventType.SIGN_CODE_SENT, userId, null);
        } catch (RuntimeException e) {
            cooldownRelease(cooldownKey);
            incidents.record(applicationId, LoanEventType.SIGN_CODE_FAILED, userId, null);
            throw e;
        }

        return smsId;
    }

    public LoanApplication confirm(UUID userId, UUID applicationId, String code, String ip, String userAgent) {
        users.assertNotBlocked(userId.toString());
        signable(userId, applicationId);

        String smsIdValue = redisTemplate.opsForValue().get(SMS_ID_PREFIX + applicationId);
        UUID smsId = smsIdValue != null ? UUID.fromString(smsIdValue) : null;

        if (smsId == null) {
            incidents.record(applicationId, LoanEventType.SIGN_CODE_FAILED, userId, null);
            throw new CodeInvalidException("code expired or not requested");
        }

        VerifyResponse response;
        try {
            response = smsClient.verify(smsId.toString(), code);
        } catch (RuntimeException e) {
            incidents.record(applicationId, LoanEventType.SIGN_CODE_FAILED, userId, null);
            throw e;
        }

        if (!response.verified()) {
            switch (response.reason()) {
                case "INVALID_CODE" -> {
                    incidents.record(applicationId, LoanEventType.SIGN_CODE_FAILED, userId, null);
                    throw new CodeInvalidException("invalid code");
                }
                case "EXPIRED" -> {
                    clearBinding(applicationId);
                    throw new CodeInvalidException("code expired or not requested");
                }
                case "TOO_MANY_ATTEMPTS" -> {
                    clearBinding(applicationId);
                    incidents.record(applicationId, LoanEventType.SIGN_CODE_BURNED, userId,
                            Map.of("reason", "TOO_MANY_ATTEMPTS"));
                    throw new CodeInvalidException("code burned after too many attempts, request a new one");
                }
                case "NOT_READY" -> throw new CodeInvalidException("SMS not yet sent, please wait");
                default -> throw new CodeInvalidException("invalid code");
            }
        }

        LoanDocument contract = contractOf(applicationId);
        if (!contract.getSha256().equals(redisTemplate.opsForValue().get(SMS_SHA_PREFIX + applicationId))) {
            clearBinding(applicationId);
            throw new CodeInvalidException("contract has changed since the code was sent, request a new code");
        }

        CustomerProfile profile = findProfile(userId);
        if (profile == null || !profile.phoneVerified()) {
            throw new CodeInvalidException("phone not verified");
        }

        LoanApplication signed = signApplication(userId, applicationId, contract, profile.phone(), ip, userAgent);
        clearBinding(applicationId);
        return signed;
    }

    @Transactional
    public void autoSignOnContractReady(LoanApplicationEvent event) {
        if (!processed.markProcessed(AUTO_SIGN_CONSUMER, event.eventId())) {
            return;
        }
        LoanApplication application = repository.findById(event.applicationId()).orElse(null);
        if (application == null || !application.isSignedAtSubmit()
                || application.getStatus() != LoanStatus.APPROVED
                || application.isOfferExpired(clock.instant())) {
            return;
        }
        LoanDocument contract = contractOf(event.applicationId());
        signApplication(application.getUserId(), event.applicationId(), contract, application.getApplicant().getPhone(),
                "auto", "auto");
    }

    private LoanApplication signApplication(UUID userId, UUID applicationId, LoanDocument contract,
                                            String phone, String ip, String userAgent) {
        return tx.execute(status -> {
            Instant now = clock.instant();
            LoanApplication application = repository.findById(applicationId).orElseThrow();
            application.activate(now);
            repository.save(application);
            signatures.save(new LoanSignature(applicationId, contract.getId(), contract.getSha256(), phone, ip,
                    userAgent, now));
            recorder.statusChanged(applicationId, LoanStatus.APPROVED, LoanStatus.ACTIVE, userId);
            outbox.publish(LoanRoutingKeys.SIGNED, LoanRoutingKeys.AGGREGATE, applicationId,
                    new LoanApplicationEvent(UUID.randomUUID(), now, applicationId, userId,
                            LoanStatus.ACTIVE.name()));
            return application;
        });
    }

    private void clearBinding(UUID applicationId) {
        redisTemplate.delete(java.util.List.of(SMS_ID_PREFIX + applicationId, SMS_SHA_PREFIX + applicationId));
    }

    private LoanApplication signable(UUID userId, UUID applicationId) {
        LoanApplication application = getOwned(userId, applicationId);
        if (application.isSignedAtSubmit()) {
            throw new InvalidStatusTransitionException(application.getStatus(), LoanStatus.ACTIVE);
        }
        if (application.getStatus() != LoanStatus.APPROVED) {
            throw new InvalidStatusTransitionException(application.getStatus(), LoanStatus.ACTIVE);
        }
        if (application.isOfferExpired(clock.instant())) {
            throw new OfferExpiredException();
        }
        return application;
    }

    private LoanApplication getOwned(UUID userId, UUID applicationId) {
        return repository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(dev.nosurprise.loan.application.LoanApplicationNotFoundException::new);
    }

    private CustomerProfile findProfile(UUID userId) {
        return customers.getProfile(userId.toString());
    }

    private LoanDocument contractOf(UUID applicationId) {
        return documents.findByApplicationIdAndType(applicationId, LoanDocument.TYPE_CONTRACT)
                .orElseThrow(() -> new DocumentNotFoundException("contract is being prepared, try again shortly"));
    }

    private void cooldownTryAcquire(String key) {
        // no-op stub
    }

    private void cooldownRelease(String key) {
        // no-op stub
    }
}
