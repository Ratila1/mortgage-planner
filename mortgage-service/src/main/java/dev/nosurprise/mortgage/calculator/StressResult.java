package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;

/**
 * Результат стресс-теста: сравнение базового и стрессового сценариев.
 */
public record StressResult(
        BigDecimal baseMonthlyPayment,
        BigDecimal stressedMonthlyPayment,
        BigDecimal baseTotalInterest,
        BigDecimal stressedTotalInterest,
        BigDecimal baseTotalPayment,
        BigDecimal stressedTotalPayment,
        BigDecimal rateDelta
) {}