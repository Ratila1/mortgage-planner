package dev.nosurprise.mortgage.web.dto;

/**
 * Итоги сценария в ответе. Деньги — строками.
 */
public record ScenarioSummaryResponse(
        String monthlyPayment,
        String overpayment,
        String totalPaid,
        int termMonths
) {}
