package dev.nosurprise.loan.jobs;

import dev.nosurprise.loan.application.LoanApplicationRepository;
import dev.nosurprise.userclient.UserClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Removes passport photos 7 days after rejection, cancellation or expiry (MICROLOANS.md §3.11).
 * The rule depends on application statuses, so it lives in loan; the User service only purges the
 * content (metadata stays). Photos referenced by a live or signed application are not removed.
 */
@Component
public class KycRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(KycRetentionJob.class);

    private final LoanApplicationRepository applications;
    private final UserClient users;
    private final Duration retention;
    private final Clock clock;

    public KycRetentionJob(LoanApplicationRepository applications, UserClient users,
                           @Value("${app.kyc.retention:7d}") Duration retention, Clock clock) {
        this.applications = applications;
        this.users = users;
        this.retention = retention;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.kyc.retention-cron:0 15 3 * * *}")
    public int purgeExpiredPassports() {
        List<UUID> ids = applications.findKycDocumentsPastRetention(clock.instant().minus(retention));
        if (ids.isEmpty()) {
            return 0;
        }
        users.purgeKyc(ids);
        log.info("kyc retention: content purge requested for {} passport photos", ids.size());
        return ids.size();
    }
}
