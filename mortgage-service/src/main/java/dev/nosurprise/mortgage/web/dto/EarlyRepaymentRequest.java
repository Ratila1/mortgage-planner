package dev.nosurprise.mortgage.web.dto;

import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Досрочное погашение в запросе. */
public record EarlyRepaymentRequest(
        @NotNull @Positive int month,
        @NotNull @Positive BigDecimal amount,
        @NotBlank String type,
        @NotBlank String mode
) {}
