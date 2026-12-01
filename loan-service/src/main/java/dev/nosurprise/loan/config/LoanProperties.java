package dev.nosurprise.loan.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

@ConfigurationProperties(prefix = "app.loan")
public record LoanProperties(int offerTtlBusinessDays, ZoneId businessZone, BigDecimal debtLoadWarningPercent,
                             Duration creditHistoryReconcileDelay, List<Integer> overdueReminderDays,
                             String overdueCron, String expiryInterval, String kycRetentionCron,
                             String creditHistoryReconcileCron, String creditHistoryCountCheckCron,
                             String stateMetricsDumpCron, String stateMetricsReportDir) {

    public LoanProperties {
        if (offerTtlBusinessDays <= 0) {
            offerTtlBusinessDays = 5;
        }
        if (businessZone == null) {
            businessZone = ZoneId.of("Europe/Minsk");
        }
        if (debtLoadWarningPercent == null) {
            debtLoadWarningPercent = BigDecimal.valueOf(50);
        }
        if (creditHistoryReconcileDelay == null) {
            creditHistoryReconcileDelay = Duration.ofMinutes(15);
        }
        if (overdueReminderDays == null) {
            overdueReminderDays = List.of(3, 7);
        }
        overdueReminderDays = List.copyOf(overdueReminderDays);
        if (overdueCron == null) {
            overdueCron = "0 10 0 * * *";
        }
        if (expiryInterval == null) {
            expiryInterval = "60s";
        }
        if (kycRetentionCron == null) {
            kycRetentionCron = "0 15 3 * * *";
        }
        if (creditHistoryReconcileCron == null) {
            creditHistoryReconcileCron = "0 5 * * * *";
        }
        if (creditHistoryCountCheckCron == null) {
            creditHistoryCountCheckCron = "0 45 3 * * *";
        }
        if (stateMetricsDumpCron == null) {
            stateMetricsDumpCron = "0 0 23 * * *";
        }
        if (stateMetricsReportDir == null) {
            stateMetricsReportDir = System.getProperty("java.io.tmpdir") + "/nosurprise-reports";
        }
    }
}
