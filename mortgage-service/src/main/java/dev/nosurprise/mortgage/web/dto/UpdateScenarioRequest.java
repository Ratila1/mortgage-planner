package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Запрос на обновление сценария. */
public record UpdateScenarioRequest(
        String name,
        String description,
        BigDecimal amount,
        BigDecimal annualRate,
        Integer years,
        String paymentType
) {}