package dev.nosurprise.mortgage.web.dto;

import dev.nosurprise.mortgage.calculator.PaymentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * POST /api/calc/stress (§5): базовые параметры расчёта + delta или deltas.
 */
public record StressRequest(
        @NotNull @DecimalMin("0.01") BigDecimal price,
        @NotNull @DecimalMin("0") BigDecimal downPayment,
        @NotNull @Min(1) @Max(360) Integer termMonths,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal annualRate,
        @NotNull PaymentType type,
        @Valid List<EarlyRepaymentRequest> earlyRepayments,
        BigDecimal delta,
        List<BigDecimal> deltas
) {}
