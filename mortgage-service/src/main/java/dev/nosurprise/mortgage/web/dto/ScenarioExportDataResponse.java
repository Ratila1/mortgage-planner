package dev.nosurprise.mortgage.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * Данные для генерации PDF сценария (internal, для pdf-service через X-Service-Token).
 * Формируется из сценария + расчёта и содержит всё, что OpenPDF пишет в документ.
 * Деньги — строками, график — строками.
 */
public record ScenarioExportDataResponse(
        String price,
        String downPayment,
        String loanAmount,
        int termMonths,
        String annualRate,
        String type,
        List<EarlyRepaymentResponse> earlyRepayments,
        Instant createdAt,
        String monthlyPayment,
        String overpayment,
        String totalPaid,
        List<ScheduleRowResponse> schedule,
        String bankName,
        String rate
) {}
