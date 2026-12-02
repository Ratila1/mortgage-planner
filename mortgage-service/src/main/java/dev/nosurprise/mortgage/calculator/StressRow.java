package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;

/**
 * Строка стресс-теста: ставка +delta и её последствия.
 */
public record StressRow(
        BigDecimal delta,
        BigDecimal monthlyPayment,
        BigDecimal overpayment
) {}
