package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;

/**
 * Строка графика платежей.
 */
public record ScheduleRow(
        int month,
        BigDecimal payment,
        BigDecimal principal,
        BigDecimal interest,
        BigDecimal earlyRepayment,
        BigDecimal remainingBalance
) {}