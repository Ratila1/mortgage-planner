package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Ответ оффера. */
public record OfferResponse(
        String offerId,
        String bankName,
        String productName,
        BigDecimal baseRate,
        BigDecimal margin,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        Integer minYears,
        Integer maxYears,
        boolean active,
        boolean special
) {}