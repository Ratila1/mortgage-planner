package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.calculator.EarlyRepayment;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;
import dev.nosurprise.mortgage.calculator.InvalidCalculationException;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.EarlyRepaymentRequest;

import java.util.List;

/**
 * CalcRequest → LoanParams. Кросс-поля ONE_TIME/REGULAR проверяет здесь:
 * DTO-валидация аннотациями этого не покрывает, а calculator сам валидирует только свою модель.
 */
public final class CalcRequestMapper {

    private CalcRequestMapper() {
    }

    public static LoanParams toParams(CalcRequest request) {
        List<EarlyRepayment> earlyRepayments = request.earlyRepayments() == null
                ? List.of()
                : request.earlyRepayments().stream().map(CalcRequestMapper::toEarlyRepayment).toList();
        return new LoanParams(request.price(), request.downPayment(), request.termMonths(),
                request.annualRate(), request.type(), earlyRepayments);
    }

    private static EarlyRepayment toEarlyRepayment(EarlyRepaymentRequest request) {
        if (request.type() == EarlyRepaymentType.ONE_TIME && request.month() == null) {
            throw new InvalidCalculationException("month is required for ONE_TIME earlyRepayment");
        }
        if (request.type() == EarlyRepaymentType.REGULAR) {
            if (request.startMonth() == null) {
                throw new InvalidCalculationException("startMonth is required for REGULAR earlyRepayment");
            }
            if (request.everyMonths() == null) {
                throw new InvalidCalculationException("everyMonths is required for REGULAR earlyRepayment");
            }
        }
        return new EarlyRepayment(request.type(), request.month(), request.startMonth(),
                request.everyMonths(), request.untilMonth(), request.amount(), request.mode());
    }
}
