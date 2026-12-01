package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;

/**
 * Экономия от досрочного погашения.
 */
public record Savings(
        BigDecimal interestSaved,
        BigDecimal monthsSaved,
        BigDecimal totalSaved
) {}