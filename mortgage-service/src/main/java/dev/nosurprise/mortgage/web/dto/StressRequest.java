package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Запрос на стресс-тест. */
public record StressRequest(
        @NotNull @DecimalMin("-100") BigDecimal rateDelta
) {}
