package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Запрос на создание сценария. */
public record CreateScenarioRequest(
        String name,
        String description,
        BigDecimal amount,
        BigDecimal annualRate,
        Integer years,
        String paymentType
) {}