package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;

/**
 * Досрочное погашение.
 */
public record EarlyRepayment(
        int month,
        BigDecimal amount,
        EarlyRepaymentType type,
        EarlyRepaymentMode mode
) {
    public EarlyRepayment {
        if (month <= 0) throw new IllegalArgumentException("month must be > 0");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }
}