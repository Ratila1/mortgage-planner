package dev.nosurprise.mortgage.web.dto;

import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;

import java.math.BigDecimal;

/** Досрочное погашение в запросе. */
public record EarlyRepaymentRequest(
        int month,
        BigDecimal amount,
        String type,
        String mode
) {}