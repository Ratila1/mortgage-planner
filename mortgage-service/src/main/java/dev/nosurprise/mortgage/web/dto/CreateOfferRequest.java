package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Запрос на создание оффера (OfferInput фронтенда). */
public record CreateOfferRequest(
        @NotBlank String bankName,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal rate,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal minDownPaymentPercent,
        @NotNull @Positive Integer maxTermMonths,
        boolean active
) {}
