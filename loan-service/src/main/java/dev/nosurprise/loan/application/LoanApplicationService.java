package dev.nosurprise.loan.application;

import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.loan.client.CodeInvalidException;
import dev.nosurprise.loan.client.CustomerClient;
import dev.nosurprise.loan.client.CustomerProfile;
import dev.nosurprise.loan.client.PhoneNotVerifiedException;
import dev.nosurprise.loan.client.ProfileData;
import dev.nosurprise.loan.client.ProfileView;
import dev.nosurprise.loan.client.SmsClient;
import dev.nosurprise.loan.client.UserClient;
import dev.nosurprise.loan.calc.LoanQuote;
import dev.nosurprise.loan.contract.LoanDocument;
import dev.nosurprise.loan.contract.LoanDocumentRepository;
import dev.nosurprise.loan.scoring.ScoringRequester;
import dev.nosurprise.loan.type.LoanType;
import dev.nosurprise.loan.type.LoanTypeInactiveException;
import dev.nosurprise.loan.type.LoanTypeService;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Действия клиента с заявкой (MICROLOANS.md §3.3): подача, отзыв, история, карточка.
 * Каждое изменение — одна транзакция: заявка, строка журнала loan_events и события outbox вместе (§4.8).
 * Пользователь, профиль, KYC — через HTTP-клиенты внешних сервисов.
 */
@Service
public class LoanApplicationService {

    private static final List<LoanStatus> ACTIVE_STATUSES =
            List.of(LoanStatus.SUBMITTED, LoanStatus.ACTIVE, LoanStatus.OVERDUE);

    private final LoanApplicationRepository repository;
    private final LoanDocumentRepository documents;
    private final LoanTypeService loanTypes;
    private final UserClient users;
    private final CustomerClient customers;
    private final SmsClient sms;
    private final LoanEventRecorder recorder;
    private final OutboxPublisher outbox;
    private final ScoringRequester scoring;
    private final Clock clock;

    public LoanApplicationService(LoanApplicationRepository repository, LoanDocumentRepository documents,
                                  LoanTypeService loanTypes, UserClient users, CustomerClient customers,
                                  SmsClient sms, LoanEventRecorder recorder, OutboxPublisher outbox,
                                  ScoringRequester scoring, Clock clock) {
        this.repository = repository;
        this.documents = documents;
        this.loanTypes = loanTypes;
        this.users = users;
        this.customers = customers;
        this.sms = sms;
        this.recorder = recorder;
        this.outbox = outbox;
        this.scoring = scoring;
        this.clock = clock;
    }

    /**
     * Подача (§3.3, шаг 5). Профиль, заявка со снимками, журнал и события — одна транзакция:
     * при любой ошибке не остаётся ни обновлённого профиля без заявки, ни заявки без события.
     * Пользователь, профиль, KYC — через HTTP-клиенты внешних сервисов.
     */
    @Transactional
    public LoanApplication submit(UUID userId, SubmitCommand command) {
        users.assertNotBlocked(userId.toString());
        LoanType type = loanTypes.get(command.loanTypeId());
        if (!type.isActive()) {
            throw new LoanTypeInactiveException();
        }
        // Сумма считается на сервере: клиенту не доверяем.
        LoanQuote quote = LoanTypeService.quote(type, command.amount(), command.termDays());
        // Проверка в коде — только ради понятной ошибки; гарантию даёт частичный уникальный индекс ниже.
        if (repository.existsByUserIdAndStatusIn(userId, ACTIVE_STATUSES)) {
            throw new ActiveApplicationExistsException();
        }
        CustomerProfile cp = customers.saveProfile(userId.toString(), toCustomerProfile(command.profile()));
        if (!customers.isPhoneVerified(userId.toString())) {
            throw new PhoneNotVerifiedException();
        }
        String kycDocumentId = customers.getKycDocumentId(userId.toString());

        Instant now = clock.instant();
        ProfileView profile = toProfileView(userId, cp, kycDocumentId);
        LoanApplication application = LoanApplication.submit(userId, type.getId(), quote, profile,
                UUID.fromString(kycDocumentId), profile.phoneVerified(), now);
        // Скоринг запрашивается в той же транзакции: заявки без запроса скоринга не бывает (CREDIT_POLICY.md §6.1).
        scoring.request(application, type, cp);
        try {
            repository.saveAndFlush(application);
        } catch (DataIntegrityViolationException ex) {
            if (isActiveApplicationConstraintViolation(ex)) {
                // Параллельный запрос успел первым: сработал uq_loan_applications_one_active.
                throw new ActiveApplicationExistsException();
            }
            throw ex;
        }
        recorder.statusChanged(application.getId(), null, LoanStatus.SUBMITTED, userId);
        publish(LoanRoutingKeys.SUBMITTED, application, now);
        return application;
    }

    @Transactional
    public LoanApplication cancel(UUID userId, UUID applicationId) {
        LoanApplication application = getOwned(userId, applicationId);
        LoanStatus from = application.getStatus();
        application.cancel(clock.instant());
        repository.save(application);
        recorder.statusChanged(applicationId, from, LoanStatus.CANCELLED, userId);
        return application;
    }

    /** История клиента из Postgres: свои действия он видит сразу, без задержки копии в Mongo (§3.12). */
    @Transactional(readOnly = true)
    public Page<LoanApplication> listOwned(UUID userId, int page, int size) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
    }

    private static boolean isActiveApplicationConstraintViolation(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "uq_loan_applications_one_active".equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    /** Чужая заявка — 404, а не 403 (§5). */
    @Transactional(readOnly = true)
    public LoanApplication getOwned(UUID userId, UUID applicationId) {
        return repository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(LoanApplicationNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public List<LoanDocument> documentsOf(UUID applicationId) {
        return documents.findByApplicationIdOrderByCreatedAt(applicationId);
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<LoanDocument>> documentsFor(List<UUID> applicationIds) {
        if (applicationIds.isEmpty()) {
            return Map.of();
        }
        return documents.findByApplicationIdInOrderByCreatedAt(applicationIds).stream()
                .collect(Collectors.groupingBy(LoanDocument::getApplicationId));
    }

    @Transactional
    public void requestContract(UUID userId, UUID applicationId) {
        LoanApplication application = getOwned(userId, applicationId);
        if (!List.of(LoanStatus.ACTIVE, LoanStatus.OVERDUE, LoanStatus.REPAID).contains(application.getStatus())
                || !application.isSignedAtSubmit()) {
            throw new InvalidStatusTransitionException(
                    "contract is not available for application " + applicationId);
        }
        Instant now = clock.instant();
        outbox.publish(LoanRoutingKeys.CONTRACT_REQUESTED, LoanRoutingKeys.AGGREGATE, applicationId,
                new LoanApplicationEvent(UUID.randomUUID(), now, applicationId, userId,
                        LoanApplicationEvent.CONTRACT_REQUESTED));
    }

    @Transactional(readOnly = true)
    public Optional<LoanNotificationView> notificationView(UUID applicationId) {
        return repository.findById(applicationId).map(application -> new LoanNotificationView(
                application.getId(), application.getUserId(), application.getStatus(), application.isSignedAtSubmit(),
                application.getDecisionComment(),
                documents.findByApplicationIdAndType(applicationId, LoanDocument.TYPE_CONTRACT)
                        .map(LoanDocument::getId).orElse(null)));
    }

    private void publish(String routingKey, LoanApplication application, Instant now) {
        outbox.publish(routingKey, LoanRoutingKeys.AGGREGATE, application.getId(),
                new LoanApplicationEvent(UUID.randomUUID(), now, application.getId(), application.getUserId(),
                        application.getStatus().name()));
    }

    private CustomerProfile toCustomerProfile(ProfileData data) {
        return new CustomerProfile(
                data.lastName(), data.firstName(), data.middleName(), data.phone(),
                data.monthlyIncome(), data.birthDate(), data.sex(), data.country(), data.city(), false);
    }

    private ProfileView toProfileView(UUID userId, CustomerProfile cp, String kycDocumentId) {
        return new ProfileView(userId, cp.lastName(), cp.firstName(), cp.middleName(), cp.phone(),
                cp.phoneVerified(), cp.monthlyIncome(), cp.birthDate(), cp.sex(), cp.country(), cp.city());
    }
}
