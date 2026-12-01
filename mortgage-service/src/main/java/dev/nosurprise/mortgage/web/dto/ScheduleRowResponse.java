package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;

/** Строка графика в ответе. */
public record ScheduleRowResponse(
        int month,
        BigDecimal payment,
        BigDecimal principal,
        BigDecimal interest,
        BigDecimal earlyRepayment,
        BigDecimal remainingBalance
) {}