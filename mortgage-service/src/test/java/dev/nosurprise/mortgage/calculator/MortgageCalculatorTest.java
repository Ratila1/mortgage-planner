package dev.nosurprise.mortgage.calculator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MortgageCalculatorTest {

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    @Nested
    @DisplayName("Аннуитетный расчёт")
    class AnnuityTests {

        @Test
        @DisplayName("эталон: 1 000 000, 12 %, 1 год → платёж 88848.79")
        void referenceValues() {
            CalculationResult result = MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.ANNUITY, List.of()));

            assertThat(result.monthlyPayment()).isEqualByComparingTo("88848.79");
            assertThat(result.schedule()).hasSize(12);

            ScheduleRow first = result.schedule().get(0);
            assertThat(first.month()).isEqualTo(1);
            assertThat(first.payment()).isEqualByComparingTo("88848.79");
            assertThat(first.interest()).isEqualByComparingTo("10000.00");
            assertThat(first.principal()).isEqualByComparingTo("78848.79");
            assertThat(first.earlyRepayment()).isEqualByComparingTo("0.00");

            ScheduleRow last = result.schedule().get(11);
            assertThat(last.remainingBalance()).isEqualByComparingTo("0.00");

            assertThat(result.totalInterest()).isEqualByComparingTo("66185.45");
            assertThat(result.totalPayment()).isEqualByComparingTo("1066185.45");
        }

        @Test
        @DisplayName("ставка 0: платёж = сумма / срок, проценты 0.00")
        void zeroRate() {
            CalculationResult result = MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("0"), 12, PaymentType.ANNUITY, List.of()));

            // 12 лет = 144 месяцев, платёж = 1000000 / 144 = 6944.44
            assertThat(result.monthlyPayment()).isEqualByComparingTo("6944.44");
            assertThat(result.schedule()).hasSize(144);
            assertThat(result.schedule()).allSatisfy(row -> assertThat(row.interest()).isEqualByComparingTo("0.00"));
            assertThat(result.totalInterest()).isEqualByComparingTo("0.00");

            ScheduleRow last = result.schedule().get(143);
            assertThat(last.payment()).isEqualByComparingTo("6944.44");
            assertThat(last.remainingBalance()).isEqualByComparingTo("0.64");
        }

        @Test
        @DisplayName("срок 1 год: 12 ежемесячных платежей")
        void oneYearTerm() {
            CalculationResult result = MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.ANNUITY, List.of()));

            assertThat(result.schedule()).hasSize(12);
            ScheduleRow row = result.schedule().get(0);
            assertThat(row.payment()).isEqualByComparingTo("88848.79");
            assertThat(row.principal()).isEqualByComparingTo("78848.79");
            assertThat(row.interest()).isEqualByComparingTo("10000.00");
            assertThat(row.remainingBalance()).isEqualByComparingTo("921151.21");
        }
    }

    @Nested
    @DisplayName("Досрочное погашение")
    class EarlyRepaymentTests {

        @Test
        @DisplayName("разовое погашение больше остатка ограничивается остатком")
        void oneTimeCappedByBalance() {
            CalculationResult result = MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.ANNUITY,
                    List.of(new EarlyRepayment(3, money("5000000"), EarlyRepaymentType.REDUCE_TERM, EarlyRepaymentMode.ONE_TIME))));

            assertThat(result.schedule()).hasSize(3);
            ScheduleRow last = result.schedule().get(2);
            assertThat(last.remainingBalance()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("REDUCE_TERM: платёж остаётся, срок сокращается")
        void reduceTermAnnuity() {
            CalculationResult result = MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.ANNUITY,
                    List.of(new EarlyRepayment(2, money("200000"), EarlyRepaymentType.REDUCE_TERM, EarlyRepaymentMode.ONE_TIME))));

            assertThat(result.schedule()).hasSize(10);
            for (int i = 0; i < 9; i++) {
                assertThat(result.schedule().get(i).payment()).isEqualByComparingTo("88848.79");
            }
            assertThat(result.schedule().get(9).remainingBalance()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("REDUCE_PAYMENT: срок остаётся, платёж пересчитывается")
        void reducePaymentAnnuity() {
            CalculationResult result = MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.ANNUITY,
                    List.of(new EarlyRepayment(3, money("100000"), EarlyRepaymentType.REDUCE_PAYMENT, EarlyRepaymentMode.ONE_TIME))));

            // Досрочное погашение в месяце 3 гасит кредит к 11-му месяцу
            assertThat(result.schedule()).hasSize(11);
            for (int i = 0; i < 3; i++) {
                assertThat(result.schedule().get(i).payment()).isEqualByComparingTo("88848.79");
            }
            ScheduleRow last = result.schedule().get(10);
            assertThat(last.remainingBalance()).isEqualByComparingTo("0.00");
        }
    }

    @Nested
    @DisplayName("Валидация")
    class ValidationTests {

        @Test
        @DisplayName("сумма <= 0 → InvalidCalculationException")
        void amountMustBePositive() {
            assertThatThrownBy(() -> MortgageCalculator.calculate(new LoanParams(
                    money("0"), money("12"), 1, PaymentType.ANNUITY, List.of())))
                    .isInstanceOf(InvalidCalculationException.class);
            assertThatThrownBy(() -> MortgageCalculator.calculate(new LoanParams(
                    money("-100"), money("12"), 1, PaymentType.ANNUITY, List.of())))
                    .isInstanceOf(InvalidCalculationException.class);
        }

        @Test
        @DisplayName("ставка < 0 → InvalidCalculationException")
        void rateMustBeNonNegative() {
            assertThatThrownBy(() -> MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("-1"), 1, PaymentType.ANNUITY, List.of())))
                    .isInstanceOf(InvalidCalculationException.class);
        }

        @Test
        @DisplayName("срок <= 0 → IllegalArgumentException (из конструктора LoanParams)")
        void yearsMustBePositive() {
            assertThatThrownBy(() -> new LoanParams(
                    money("1000000"), money("12"), 0, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new LoanParams(
                    money("1000000"), money("12"), -1, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("срок > 50 → InvalidCalculationException")
        void yearsMaxBound() {
            assertThatThrownBy(() -> MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 51, PaymentType.ANNUITY, List.of())))
                    .isInstanceOf(InvalidCalculationException.class);
        }
    }

    @Nested
    @DisplayName("Стресс-тест")
    class StressTests {

        @Test
        @DisplayName("повышение ставки увеличивает платёж и переплату")
        void stressTest() {
            LoanParams params = new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.ANNUITY, List.of());
            StressResult result = MortgageCalculator.stressTest(params, money("2"));

            assertThat(result.stressedMonthlyPayment()).isGreaterThan(result.baseMonthlyPayment());
            assertThat(result.stressedTotalInterest()).isGreaterThan(result.baseTotalInterest());
            assertThat(result.rateDelta()).isEqualByComparingTo("2");
        }
    }

    @Nested
    @DisplayName("Дифференцированный платеж")
    class DifferentiatedTests {

        @Test
        @DisplayName("не поддерживается → UnsupportedOperationException")
        void notSupported() {
            assertThatThrownBy(() -> MortgageCalculator.calculate(new LoanParams(
                    money("1000000"), money("12"), 1, PaymentType.DIFFERENTIATED, List.of())))
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }
}
