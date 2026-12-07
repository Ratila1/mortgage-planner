package dev.nosurprise.loan.application;

import dev.nosurprise.common.kyc.KycMetadata;
import dev.nosurprise.common.outbox.OutboxPublisher;
import dev.nosurprise.common.profile.ProfileView;
import dev.nosurprise.common.account.PhoneNotVerifiedException;
import dev.nosurprise.loan.calc.LoanQuote;
import dev.nosurprise.loan.contract.LoanDocument;
import dev.nosurprise.loan.contract.LoanDocumentRepository;
import dev.nosurprise.loan.scoring.ScoringRequester;
import dev.nosurprise.loan.type.LoanType;
import dev.nosurprise.loan.type.LoanTypeInactiveException;
import dev.nosurprise.loan.type.LoanTypeService;
import dev.nosurprise.userclient.UserClient;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Client actions on an application (MICROLOANS.md §3.3): submit, cancel, history, card.
 * Each change is one transaction: application, loan_events row and outbox events together (§4.8).
 * Profile and KYC now belong to the User service: the profile is saved there before the application
 * is created, so a later failure can leave the profile updated (accepted: no distributed transaction).
 */
@Service
public class LoanApplicationService {

    private static final List<LoanStatus> ACTIVE_STATUSES =
            List.of(LoanStatus.SUBMITTED, LoanStatus.APPROVED, LoanStatus.ACTIVE, LoanStatus.OVERDUE);

    private final LoanApplicationRepository repository;
    private final LoanDocumentRepository documents;
    private final LoanTypeService loanTypes;
    private final UserClient users;
    private final LoanEventRecorder recorder;
    private final OutboxPublisher outbox;
    private final ScoringRequester scoring;
    private final Clock clock;

    public LoanApplicationService(LoanApplicationRepository repository, LoanDocumentRepository documents,
                                  LoanTypeService loanTypes, UserClient users, LoanEventRecorder recorder,
                                  OutboxPublisher outbox, ScoringRequester scoring, Clock clock) {
        this.repository = repository;
        this.documents = documents;
        this.loanTypes = loanTypes;
        this.users = users;
        this.recorder = recorder;
        this.outbox = outbox;
        this.scoring = scoring;
        this.clock = clock;
    }

    /**
     * Submission (§3.3, step 5). The profile lives in User: it is upserted there first, then the
     * application with snapshots, the journal and the events are written in one local transaction.
     */
    @Transactional
    public LoanApplication submit(UUID userId, SubmitCommand command) {
        users.assertNotBlocked(userId);
        LoanType type = loanTypes.get(command.loanTypeId());
        if (!type.isActive()) {
            throw new LoanTypeInactiveException();
        }
        // The amount is calculated on the server: the client is not trusted.
        LoanQuote quote = LoanTypeService.quote(type, command.amount(), command.termDays());
        // The code check exists only for a clear error; the partial unique index guarantees it.
        if (repository.existsByUserIdAndStatusIn(userId, ACTIVE_STATUSES)) {
            throw new ActiveApplicationExistsException();
        }
        ProfileView profile = users.saveProfile(userId, command.profile());
        // SMS is confirmed in the form before submission: without it no application is created.
        if (!profile.phoneVerified()) {
            throw new PhoneNotVerifiedException();
        }
        KycMetadata passport = users.requireUsablePassport(userId);

        Instant now = clock.instant();
        LoanApplication application = LoanApplication.submit(userId, type.getId(), quote, profile, passport.id(),
                profile.phoneVerified(), now);
        // Scoring is requested in the same transaction: there is no application without a scoring request.
        scoring.request(application, type, profile);
        try {
            repository.saveAndFlush(application);
        } catch (DataIntegrityViolationException ex) {
            // A parallel request won: uq_loan_applications_one_active (V15) fired.
            throw new ActiveApplicationExistsException();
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

    /** Client history from Postgres: own actions are visible immediately, without the Mongo copy lag. */
    @Transactional(readOnly = true)
    public Page<LoanApplication> listOwned(UUID userId, int page, int size) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
    }

    /** Another client's application is 404, not 403 (§5). */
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
}
