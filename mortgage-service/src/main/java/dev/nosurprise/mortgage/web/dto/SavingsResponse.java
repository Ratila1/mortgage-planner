package dev.nosurprise.mortgage.web.dto;

/**
 * «Сэкономили» (§5): эффект досрочных погашений.
 */
public record SavingsResponse(
        String overpaymentSaved,
        int monthsSaved
) {}
