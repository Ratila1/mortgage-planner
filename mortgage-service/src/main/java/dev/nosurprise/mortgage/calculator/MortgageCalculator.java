package dev.nosurprise.mortgage.calculator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Калькулятор ипотеки — чистая библиотека без Spring (§Этап C).
 * Перенесён из монолита dev.nosurprise.calculator.
 * Все денежные операции через BigDecimal с SCALE=2, HALF_UP (§5 INSTRUCTION.md).
 */
public class MortgageCalculator {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    public static final int MAX_YEARS = 50;

    public MortgageCalculator() {}

    /**
     * Рассчитывает полный график платежей и итоговые суммы.
     *
     * @param params параметры кредита
     * @return результат расчёта с графиком и суммами
     */
    public static CalculationResult calculate(LoanParams params) {
        validate(params);

        BigDecimal monthlyRate = params.annualRate()
                .divide(HUNDRED, 10, RoundingMode.HALF_UP)
                .divide(BigDecimal.valueOf(12), 10, RoundingMode.HALF_UP);

        int totalMonths = params.years() * 12;

        BigDecimal monthlyPayment;
        if (params.paymentType() == PaymentType.ANNUITY) {
            monthlyPayment = calculateAnnuityPayment(params.amount(), monthlyRate, totalMonths);
        } else {
            throw new UnsupportedOperationException("Only annuity supported for now");
        }

        List<ScheduleRow> schedule = new ArrayList<>(totalMonths);
        BigDecimal remainingPrincipal = params.amount();
        BigDecimal totalInterest = BigDecimal.ZERO;
        BigDecimal totalPrincipal = BigDecimal.ZERO;
        BigDecimal totalEarlyRepayment = BigDecimal.ZERO;

        for (int month = 1; month <= totalMonths; month++) {
            // Проценты за текущий месяц
            BigDecimal interestPayment = remainingPrincipal.multiply(monthlyRate)
                    .setScale(SCALE, ROUNDING);

            // Основной долг в платеже
            BigDecimal principalPayment = monthlyPayment.subtract(interestPayment);

            // Досрочное погашение (если есть на этот месяц)
            BigDecimal earlyRepayment = BigDecimal.ZERO;
            if (params.earlyRepayments() != null) {
                for (EarlyRepayment er : params.earlyRepayments()) {
                    if (er.month() == month) {
                        earlyRepayment = earlyRepayment.add(er.amount());
                    }
                }
            }

            // Нельзя погасить больше, чем остаток основного долга
            if (earlyRepayment.compareTo(remainingPrincipal.subtract(principalPayment)) > 0) {
                earlyRepayment = remainingPrincipal.subtract(principalPayment);
            }

            remainingPrincipal = remainingPrincipal.subtract(principalPayment).subtract(earlyRepayment);
            if (remainingPrincipal.compareTo(BigDecimal.ZERO) < 0) {
                remainingPrincipal = BigDecimal.ZERO;
            }

            totalInterest = totalInterest.add(interestPayment);
            totalPrincipal = totalPrincipal.add(principalPayment);
            totalEarlyRepayment = totalEarlyRepayment.add(earlyRepayment);

            schedule.add(new ScheduleRow(
                    month,
                    monthlyPayment,
                    principalPayment,
                    interestPayment,
                    earlyRepayment,
                    remainingPrincipal.max(BigDecimal.ZERO)
            ));

            if (remainingPrincipal.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
        }

        BigDecimal totalPayment = monthlyPayment.multiply(BigDecimal.valueOf(schedule.size()))
                .add(totalEarlyRepayment);

        return new CalculationResult(
                monthlyPayment,
                totalPayment,
                totalInterest,
                totalPrincipal,
                totalEarlyRepayment,
                schedule,
                new LoanSummary(params.amount(), params.annualRate(), params.years(), params.paymentType())
        );
    }

    /**
     * Рассчитывает аннуитетный платёж.
     */
    private static BigDecimal calculateAnnuityPayment(BigDecimal amount, BigDecimal monthlyRate, int months) {
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            return amount.divide(BigDecimal.valueOf(months), SCALE, ROUNDING);
        }
        BigDecimal onePlusRate = BigDecimal.ONE.add(monthlyRate);
        BigDecimal pow = onePlusRate.pow(months);
        BigDecimal numerator = amount.multiply(monthlyRate).multiply(pow);
        BigDecimal denominator = pow.subtract(BigDecimal.ONE);
        return numerator.divide(denominator, SCALE, ROUNDING);
    }

    /**
     * Валидация параметров.
     */
    private static void validate(LoanParams params) {
        if (params.amount() == null || params.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidCalculationException("Loan amount must be positive");
        }
        if (params.annualRate() == null || params.annualRate().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidCalculationException("Annual rate must be non-negative");
        }
        if (params.years() <= 0) {
            throw new InvalidCalculationException("Years must be positive");
        }
        if (params.years() > MAX_YEARS) {
            throw new InvalidCalculationException("Years must not exceed " + MAX_YEARS);
        }
    }

    /**
     * Стресс-тест: расчёт при повышении ставки на delta процентных пунктов.
     */
    public static StressResult stressTest(LoanParams params, BigDecimal rateDelta) {
        LoanParams stressedParams = new LoanParams(
                params.amount(),
                params.annualRate().add(rateDelta),
                params.years(),
                params.paymentType(),
                params.earlyRepayments()
        );
        CalculationResult base = calculate(params);
        CalculationResult stressed = calculate(stressedParams);

        return new StressResult(
                base.monthlyPayment(),
                stressed.monthlyPayment(),
                base.totalInterest(),
                stressed.totalInterest(),
                base.totalPayment(),
                stressed.totalPayment(),
                rateDelta
        );
    }
}