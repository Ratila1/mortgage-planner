package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Запрос на создание оффера. */
public record CreateOfferRequest(
        @NotBlank String bankName,
        @NotBlank String productName,
        @NotNull @DecimalMin("0") BigDecimal baseRate,
        @NotNull @DecimalMin("0") BigDecimal margin,
        @NotNull @Positive BigDecimal minAmount,
        @NotNull @Positive BigDecimal maxAmount,
        @Positive Integer minYears,
        @Positive Integer maxYears,
        boolean active,
        boolean special
) {}
