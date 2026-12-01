package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Запрос на обновление оффера. */
public record UpdateOfferRequest(
        String bankName,
        String productName,
        @DecimalMin("0") BigDecimal baseRate,
        @DecimalMin("0") BigDecimal margin,
        @Positive BigDecimal minAmount,
        @Positive BigDecimal maxAmount,
        @Positive Integer minYears,
        @Positive Integer maxYears,
        Boolean active,
        Boolean special
) {}
