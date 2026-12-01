package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Запрос на обновление оффера. */
public record UpdateOfferRequest(
        String bankName,
        String productName,
        BigDecimal baseRate,
        BigDecimal margin,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        Integer minYears,
        Integer maxYears,
        Boolean active,
        Boolean special
) {}