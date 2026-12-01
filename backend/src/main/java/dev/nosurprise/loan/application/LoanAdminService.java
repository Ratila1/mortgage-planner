package dev.nosurprise.loan.application;

import dev.nosurprise.common.kyc.KycContent;
import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.common.profile.ProfileView;
import dev.nosurprise.loan.ConcurrentModificationException;
import dev.nosurprise.loan.LoanProperties;
import dev.nosurprise.loan.calc.BusinessDays;
import dev.nosurprise.loan.scoring.ScoringRequester;
import dev.nosurprise.loan.type.LoanTypeService;
import dev.nosurprise.userclient.UserClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Admin actions on applications (MICROLOANS.md §3.4): list, card, approve, reject, mark repaid,
 * re-request scoring. Every decision carries a version: two admins cannot decide twice (§7.7).
 * Approval requires a completed scoring; rejection is possible at any moment.
 * Profile and KYC content come from the User service.
 */
@Service
public class LoanAdminService {

    private static final Logger log = LoggerFactory.getLogger(LoanAdminService.class);

    private final LoanApplicationRepository repository;
    private final LoanEventRecorder recorder;
    private final OutboxPublisher outbox;
    private final LoanProperties properties;
    private final ScoringRequester scoring;
    private final LoanTypeService loanTypes;
    private final UserClient users;
    private final Clock clock;

    public LoanAdminService(LoanApplicationRepository repository, LoanEventRecorder recorder, OutboxPublisher outbox,
                            LoanProperties properties, ScoringRequester scoring, LoanTypeService loanTypes,
                            UserClient users, Clock clock) {
        this.repository = repository;
        this.recorder = recorder;
        this.outbox = outbox;
        this.properties = properties;
        this.scoring = scoring;
        this.loanTypes = loanTypes;
        this.users = users;
        this.clock = clock;
    }

    /** The list is built from loan_applications only: applicant data comes from the snapshot (§4.7). */
    @Transactional(readOnly = true)
    public Page<LoanApplication> list(LoanStatus status, String query, int page, int size) {
        String q = (query == null || query.isBlank())
                ? null
                : "%" + query.trim().toLowerCase(java.util.Locale.ROOT) + "%";
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return repository.search(status, q, pageable);
    }

    @Transactional(readOnly = true)
    public LoanApplication get(UUID applicationId) {
        return repository.findById(applicationId).orElseThrow(LoanApplicationNotFoundException::new);
    }

    @Transactional
    public LoanApplication approve(UUID applicationId, UUID adminId, String comment, long version) {
        LoanApplication application = decidable(applicationId, adminId, version);
        if (!application.isScoredForDecision()) {
            throw new ScoringRequiredException();
        }
        Instant now = clock.instant();
        Instant expiresAt = BusinessDays.plus(now, properties.offerTtlBusinessDays(), properties.businessZone());
        application.approve(adminId, blankToNull(comment), now, expiresAt);
        return save(application, LoanStatus.SUBMITTED, adminId, LoanRoutingKeys.APPROVED, now);
    }

    @Transactional
    public LoanApplication reject(UUID applicationId, UUID adminId, String reason, long version) {
        LoanApplication application = decidable(applicationId, adminId, version);
        Instant now = clock.instant();
        application.reject(adminId, reason.trim(), now);
        return save(application, LoanStatus.SUBMITTED, adminId, LoanRoutingKeys.REJECTED, now);
    }

    /**
     * Manual "repaid" mark: the platform has no payments, the admin sets it when the client paid.
     * From ACTIVE and OVERDUE; paidAt defaults to today (CREDIT_POLICY.md §5.1).
     */
    @Transactional
    public LoanApplication markRepaid(UUID applicationId, UUID adminId, long version, LocalDate paidAt) {
        LoanApplication application = decidable(applicationId, adminId, version);
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, properties.businessZone());
        LoanStatus from = application.getStatus();
        application.markRepaid(now, paidAt == null ? today : paidAt, today);
        return save(application, from, adminId, LoanRoutingKeys.REPAID, now);
    }

    /**
     * Re-request scoring (CREDIT_POLICY.md §6.3): the answer never arrived (DLQ) or the application
     * predates scoring. Only SUBMITTED; a late answer to the previous request is ignored.
     */
    @Transactional
    public LoanApplication requestScoring(UUID applicationId) {
        LoanApplication application = get(applicationId);
        if (application.getStatus() != LoanStatus.SUBMITTED) {
            throw new InvalidStatusTransitionException(application.getStatus(), LoanStatus.SUBMITTED);
        }
        ProfileView profile = users.requireProfile(application.getUserId());
        scoring.request(application, loanTypes.get(application.getLoanTypeId()), profile);
        return repository.save(application);
    }

    /**
     * Passport photo for an admin. The view audit (adminId + IP) is written here, before the call,
     * so the existing log is not lost when User fails.
     */
    @Transactional(readOnly = true)
    public KycContent passport(UUID applicationId, UUID adminId, String ip) {
        LoanApplication application = get(applicationId);
        UUID documentId = application.getApplicant().getKycDocumentId();
        log.info("kyc document viewed: documentId={}, adminId={}, ip={}", documentId, adminId, ip);
        return users.loadKyc(application.getUserId(), documentId);
    }

    private LoanApplication decidable(UUID applicationId, UUID adminId, long version) {
        LoanApplication application = get(applicationId);
        ConcurrentModificationException.check(application.getVersion(), version);
        if (application.getUserId().equals(adminId)) {
            throw new SelfDecisionForbiddenException();
        }
        return application;
    }

    private LoanApplication save(LoanApplication application, LoanStatus from, UUID adminId, String routingKey,
                                 Instant now) {
        repository.save(application);
        recorder.statusChanged(application.getId(), from, application.getStatus(), adminId);
        outbox.publish(routingKey, LoanRoutingKeys.AGGREGATE, application.getId(),
                new LoanApplicationEvent(UUID.randomUUID(), now, application.getId(), application.getUserId(),
                        application.getStatus().name()));
        return application;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
