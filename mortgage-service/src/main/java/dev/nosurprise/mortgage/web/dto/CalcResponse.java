package dev.nosurprise.mortgage.web.dto;

import java.math.BigDecimal;
import java.util.List;

/** Ответ расчёта ипотеки. */
public record CalcResponse(
        String calcId,
        BigDecimal monthlyPayment,
        BigDecimal totalPayment,
        BigDecimal totalInterest,
        BigDecimal totalPrincipal,
        BigDecimal totalEarlyRepayment,
        List<ScheduleRowResponse> schedule,
        LoanSummaryResponse summary
) {}