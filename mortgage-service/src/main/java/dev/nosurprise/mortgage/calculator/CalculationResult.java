package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;
import java.util.List;

/**
 * Результат расчёта ипотеки.
 */
public record CalculationResult(
        BigDecimal monthlyPayment,
        BigDecimal totalPayment,
        BigDecimal totalInterest,
        BigDecimal totalPrincipal,
        BigDecimal totalEarlyRepayment,
        List<ScheduleRow> schedule,
        LoanSummary summary
) {}