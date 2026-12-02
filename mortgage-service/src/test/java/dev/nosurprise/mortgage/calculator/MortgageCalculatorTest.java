package dev.nosurprise.mortgage.calculator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MortgageCalculatorTest {

    private final MortgageCalculator calculator = new MortgageCalculator();

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static LoanParams params(String amount, String rate, int months, PaymentType type,
                                     List<EarlyRepayment> earlyRepayments) {
        return new LoanParams(money(amount), BigDecimal.ZERO, months, money(rate), type, earlyRepayments);
    }

    @Nested
    @DisplayName("Аннуитетный расчёт")
    class AnnuityTests {

        @Test
        @DisplayName("эталон: 1 000 000, 12 %, 12 месяцев")
        void referenceValues() {
            CalculationResult result = calculator.calculate(
                    params("1000000", "12", 12, PaymentType.ANNUITY, List.of()));

            assertThat(result.summary().monthlyPayment()).isEqualByComparingTo("88848.79");
            assertThat(result.schedule()).hasSize(12);

            ScheduleRow first = result.schedule().get(0);
            assertThat(first.month()).isEqualTo(1);
            assertThat(first.payment()).isEqualByComparingTo("88848.79");
            assertThat(first.interest()).isEqualByComparingTo("10000.00");
            assertThat(first.principal()).isEqualByComparingTo("78848.79");
            assertThat(first.earlyRepayment()).isEqualByComparingTo("0.00");

            ScheduleRow last = result.schedule().get(11);
            assertThat(last.balance()).isEqualByComparingTo("0.00");
            assertThat(result.summary().overpayment()).isEqualByComparingTo("66185.45");
            assertThat(result.summary().totalPaid()).isEqualByComparingTo("1066185.45");
        }

        @Test
        @DisplayName("ставка 0: платёж = сумма / срок, проценты 0.00")
        void zeroRate() {
            CalculationResult result = calculator.calculate(
                    params("1000000", "0", 144, PaymentType.ANNUITY, List.of()));

            assertThat(result.summary().monthlyPayment()).isEqualByComparingTo("6944.44");
            assertThat(result.schedule()).hasSize(144);
            assertThat(result.schedule()).allSatisfy(row ->
                    assertThat(row.interest()).isEqualByComparingTo("0.00"));
            assertThat(result.summary().overpayment()).isEqualByComparingTo("0.00");

            ScheduleRow last = result.schedule().get(143);
            assertThat(last.payment()).isEqualByComparingTo("6945.08");
            assertThat(last.balance()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("остаток по графику полностью гасится последним платежом")
        void lastPaymentClosesBalance() {
            CalculationResult result = calculator.calculate(
                    params("1000000", "12", 12, PaymentType.ANNUITY, List.of()));

            assertThat(result.schedule()).hasSize(12);
            ScheduleRow first = result.schedule().get(0);
            assertThat(first.payment()).isEqualByComparingTo("88848.79");
            assertThat(first.principal()).isEqualByComparingTo("78848.79");
            assertThat(first.interest()).isEqualByComparingTo("10000.00");
            assertThat(first.balance()).isEqualByComparingTo("921151.21");
            assertThat(result.schedule().get(11).balance()).isEqualByComparingTo("0.00");
        }
    }

    @Nested
    @DisplayName("Досрочное погашение")
    class EarlyRepaymentTests {

        @Test
        @DisplayName("разовое погашение больше остатка ограничивается остатком")
        void oneTimeCappedByBalance() {
            CalculationResult result = calculator.calculate(params("1000000", "12", 12, PaymentType.ANNUITY,
                    List.of(EarlyRepayment.oneTime(3, money("5000000"), EarlyRepaymentMode.REDUCE_TERM))));

            assertThat(result.schedule()).hasSize(3);
            assertThat(result.schedule().get(2).balance()).isEqualByComparingTo("0.00");
            assertThat(result.schedule().get(2).earlyRepayment()).isGreaterThan(money("0.00"));
        }

        @Test
        @DisplayName("REDUCE_TERM сохраняет платёж и сокращает срок")
        void reduceTermAnnuity() {
            CalculationResult result = calculator.calculate(params("1000000", "12", 12, PaymentType.ANNUITY,
                    List.of(EarlyRepayment.oneTime(2, money("200000"), EarlyRepaymentMode.REDUCE_TERM))));

            assertThat(result.schedule().size()).isLessThan(12);
            assertThat(result.schedule().get(0).payment()).isEqualByComparingTo("88848.79");
            assertThat(result.schedule().get(1).payment()).isEqualByComparingTo("88848.79");
            assertThat(result.schedule().get(result.schedule().size() - 1).balance())
                    .isEqualByComparingTo("0.00");
            assertThat(result.savings().monthsSaved()).isPositive();
        }

        @Test
        @DisplayName("REDUCE_PAYMENT пересчитывает платёж на оставшийся срок")
        void reducePaymentAnnuity() {
            CalculationResult result = calculator.calculate(params("1000000", "12", 12, PaymentType.ANNUITY,
                    List.of(EarlyRepayment.oneTime(3, money("100000"), EarlyRepaymentMode.REDUCE_PAYMENT))));

            assertThat(result.schedule()).hasSize(12);
            assertThat(result.schedule().get(0).payment()).isEqualByComparingTo("88848.79");
            assertThat(result.schedule().get(1).payment()).isEqualByComparingTo("88848.79");
            assertThat(result.schedule().get(3).payment()).isLessThan(result.schedule().get(2).payment());
            assertThat(result.schedule().get(11).balance()).isEqualByComparingTo("0.00");
        }
    }

    @Nested
    @DisplayName("Валидация")
    class ValidationTests {

        @Test
        @DisplayName("цена <= 0 отклоняется")
        void amountMustBePositive() {
            assertThatThrownBy(() -> params("0", "12", 12, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
            assertThatThrownBy(() -> params("-100", "12", 12, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
        }

        @Test
        @DisplayName("ставка вне диапазона отклоняется")
        void rateMustBeValid() {
            assertThatThrownBy(() -> params("1000000", "-1", 12, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
            assertThatThrownBy(() -> params("1000000", "101", 12, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
        }

        @Test
        @DisplayName("срок должен быть от 1 до 360 месяцев")
        void termMustBeWithinBounds() {
            assertThatThrownBy(() -> params("1000000", "12", 0, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
            assertThatThrownBy(() -> params("1000000", "12", 361, PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
        }

        @Test
        @DisplayName("первоначальный взнос должен быть меньше цены")
        void downPaymentMustBeLessThanPrice() {
            assertThatThrownBy(() -> new LoanParams(money("1000000"), money("1000000"), 12,
                    money("12"), PaymentType.ANNUITY, List.of()))
                    .isInstanceOf(InvalidCalculationException.class);
        }
    }

    @Nested
    @DisplayName("Дифференцированный платеж")
    class DifferentiatedTests {

        @Test
        @DisplayName("основной долг равномерно распределяется по графику")
        void principalIsEvenlyDistributed() {
            CalculationResult result = calculator.calculate(
                    params("120000", "12", 12, PaymentType.DIFFERENTIATED, List.of()));

            assertThat(result.schedule()).hasSize(12);
            assertThat(result.schedule()).allSatisfy(row ->
                    assertThat(row.principal()).isEqualByComparingTo("10000.00"));
            assertThat(result.schedule().get(0).payment())
                    .isGreaterThan(result.schedule().get(11).payment());
            assertThat(result.schedule().get(11).balance()).isEqualByComparingTo("0.00");
        }
    }
}
