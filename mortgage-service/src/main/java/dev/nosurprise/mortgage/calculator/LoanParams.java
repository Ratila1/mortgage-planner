package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;
import java.util.List;

/**
 * Параметры кредита для расчёта (§5 INSTRUCTION.md: деньги — BigDecimal, в JSON строки).
 * Immutable record для thread-safety.
 */
public record LoanParams(
        BigDecimal amount,
        BigDecimal annualRate,
        int years,
        PaymentType paymentType,
        List<EarlyRepayment> earlyRepayments
) {
    public LoanParams {
        if (amount == null) throw new IllegalArgumentException("amount is required");
        if (annualRate == null) throw new IllegalArgumentException("annualRate is required");
        if (years <= 0) throw new IllegalArgumentException("years must be > 0");
        if (paymentType == null) throw new IllegalArgumentException("paymentType is required");
    }
}