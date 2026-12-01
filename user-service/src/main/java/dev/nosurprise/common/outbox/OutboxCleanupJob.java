package dev.nosurprise.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Daily cleanup of published outbox rows. The user service has no consumers, so there is no
 * processed_events table here (idempotency marks live in Auth and SMS).
 */
@Component
public class OutboxCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(OutboxCleanupJob.class);

    private final OutboxEventRepository repository;
    private final OutboxProperties properties;
    private final Clock clock;

    public OutboxCleanupJob(OutboxEventRepository repository, OutboxProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.outbox.cleanup-cron:0 30 3 * * *}")
    @Transactional
    public void cleanup() {
        Instant now = clock.instant();
        int outbox = repository.deletePublishedBefore(now.minus(properties.retention()));
        log.info("outbox cleanup: {} published events removed", outbox);
    }
}
