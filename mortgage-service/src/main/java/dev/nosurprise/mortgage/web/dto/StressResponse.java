package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Ответ стресс-теста. */
public record StressResponse(
        BigDecimal baseMonthlyPayment,
        BigDecimal stressedMonthlyPayment,
        BigDecimal baseTotalInterest,
        BigDecimal stressedTotalInterest,
        BigDecimal baseTotalPayment,
        BigDecimal stressedTotalPayment,
        BigDecimal rateDelta
) {}