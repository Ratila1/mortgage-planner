package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Сводка по кредиту в ответе. */
public record LoanSummaryResponse(
        BigDecimal amount,
        BigDecimal annualRate,
        int years,
        String paymentType
) {}