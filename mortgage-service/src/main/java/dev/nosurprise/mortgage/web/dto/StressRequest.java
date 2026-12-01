package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Запрос на стресс-тест. */
public record StressRequest(
        BigDecimal rateDelta
) {}