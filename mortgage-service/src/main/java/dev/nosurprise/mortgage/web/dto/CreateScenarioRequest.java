package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Запрос на создание сценария. */
public record CreateScenarioRequest(
        @NotBlank String name,
        String description,
        @Positive BigDecimal amount,
        @DecimalMin("0") BigDecimal annualRate,
        @Positive @Max(50) Integer years,
        String paymentType
) {}
