package dev.nosurprise.pdf.client;

import java.time.Instant;
import java.util.List;

/**
 * Данные сценария для генерации PDF (ответ internal endpoint mortgage-service).
 * Зеркалит поля {@code ScenarioExportDataResponse}: деньги — строками, график — строками.
 */
public record ScenarioExportData(
        String price,
        String downPayment,
        String loanAmount,
        int termMonths,
        String annualRate,
        String type,
        List<EarlyRepaymentRow> earlyRepayments,
        Instant createdAt,
        String monthlyPayment,
        String overpayment,
        String totalPaid,
        List<ScheduleRow> schedule,
        String bankName,
        String rate) {

    public record EarlyRepaymentRow(String type, int month, int startMonth, int everyMonths, int untilMonth, String amount) {
    }

    public record ScheduleRow(int month, String payment, String principal, String interest, String earlyRepayment, String balance) {
    }

    public static ScenarioExportData empty() {
        return new ScenarioExportData(null, null, null, 0, null, null, null, null, null, null, null, List.of(), null, null);
    }
}
