package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Запрос на обновление оффера; null-поля не меняются. */
public record UpdateOfferRequest(
        String bankName,
        @DecimalMin("0") @DecimalMax("100") BigDecimal rate,
        @DecimalMin("0") @DecimalMax("100") BigDecimal minDownPaymentPercent,
        @Positive Integer maxTermMonths,
        Boolean active
) {}
