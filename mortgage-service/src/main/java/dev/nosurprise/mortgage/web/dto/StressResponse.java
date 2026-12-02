package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/**
 * Строка стресс-теста: ставка +delta и её последствия.
 */
public record StressResponse(
        BigDecimal delta,
        String monthlyPayment,
        String overpayment
) {}
