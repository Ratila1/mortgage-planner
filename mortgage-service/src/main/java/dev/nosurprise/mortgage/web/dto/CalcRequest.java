package dev.nosurprise.mortgage.web.dto;

import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;
import dev.nosurprise.mortgage.calculator.PaymentType;

import java.math.BigDecimal;
import java.util.List;

/** Запрос на расчёт ипотеки. */
public record CalcRequest(
        BigDecimal amount,
        BigDecimal annualRate,
        int years,
        String paymentType,
        String offerId,
        List<EarlyRepaymentRequest> earlyRepayments
) {}