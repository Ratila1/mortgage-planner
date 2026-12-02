package dev.nosurprise.mortgage.web.dto;

import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;

/**
 * Досрочное погашение в ответе сценария. Деньги — строкой.
 */
public record EarlyRepaymentResponse(
        EarlyRepaymentType type,
        Integer month,
        Integer startMonth,
        Integer everyMonths,
        Integer untilMonth,
        String amount,
        EarlyRepaymentMode mode
) {}
