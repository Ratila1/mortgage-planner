package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;

/**
 * Сводка по кредиту.
 */
public record LoanSummary(
        BigDecimal amount,
        BigDecimal annualRate,
        int years,
        PaymentType paymentType
) {}