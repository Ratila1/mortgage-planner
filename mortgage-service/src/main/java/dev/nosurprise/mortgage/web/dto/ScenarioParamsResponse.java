package dev.nosurprise.mortgage.web.dto;

import java.util.List;

/**
 * Параметры сценария в ответе: полный вход калькулятора. Деньги — строками.
 */
public record ScenarioParamsResponse(
        String price,
        String downPayment,
        int termMonths,
        String annualRate,
        String type,
        List<EarlyRepaymentResponse> earlyRepayments
) {}
