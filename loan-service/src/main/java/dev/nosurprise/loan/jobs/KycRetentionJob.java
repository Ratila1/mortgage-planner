package dev.nosurprise.loan.jobs;

import dev.nosurprise.loan.application.LoanApplicationRepository;
import dev.nosurprise.loan.client.KycClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Удаление фото паспорта через 7 дней после отказа, отмены или истечения заявки (MICROLOANS.md §3.11).
 * Живёт в loan, а не в customer: правило зависит от статусов заявок, а customer о займах не знает.
 * Фото, на которое ссылается живая или подписанная заявка, не удаляется.
 * KYC-операции — через HTTP-клиент customer-сервиса.
 */
@Component
public class KycRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(KycRetentionJob.class);

    private final LoanApplicationRepository applications;
    private final KycClient kyc;
    private final Duration retention;
    private final Clock clock;

    public KycRetentionJob(LoanApplicationRepository applications, KycClient kyc,
                           @Value("${app.kyc.retention:7d}") Duration retention,
                           Clock clock) {
        this.applications = applications;
        this.kyc = kyc;
        this.retention = retention;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.kyc.retention-cron:0 15 3 * * *}")
    @Transactional
    public int purgeExpiredPassports() {
        List<UUID> ids = applications.findKycDocumentsPastRetention(clock.instant().minus(retention));
        List<String> idStrings = ids.stream().map(UUID::toString).collect(Collectors.toList());
        int purged = kyc.purgeContent(idStrings);
        if (purged > 0) {
            log.info("kyc retention: content of {} passport photos removed", purged);
        }
        return purged;
    }
}
