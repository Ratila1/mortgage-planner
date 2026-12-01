package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Ответ сценария. */
public record ScenarioResponse(
        String scenarioId,
        String calcId,
        String name,
        String description,
        BigDecimal amount,
        BigDecimal annualRate,
        Integer years,
        String paymentType,
        BigDecimal monthlyPayment,
        BigDecimal totalPayment,
        BigDecimal totalInterest,
        BigDecimal totalOverpayment
) {}