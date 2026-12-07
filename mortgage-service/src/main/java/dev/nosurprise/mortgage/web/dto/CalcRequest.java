package dev.nosurprise.mortgage.web.dto;

import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;
import dev.nosurprise.mortgage.calculator.PaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

/** Запрос на расчёт ипотеки. */
public record CalcRequest(
        @NotNull @Positive BigDecimal amount,
        @NotNull @DecimalMin("0") BigDecimal annualRate,
        @NotNull @Positive @Max(50) int years,
        @NotBlank String paymentType,
        String offerId,
        List<EarlyRepaymentRequest> earlyRepayments
) {}
