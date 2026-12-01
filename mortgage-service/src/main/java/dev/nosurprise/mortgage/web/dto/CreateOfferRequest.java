package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Запрос на создание оффера. */
public record CreateOfferRequest(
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