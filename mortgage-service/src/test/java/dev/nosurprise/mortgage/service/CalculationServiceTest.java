package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.EarlyRepayment;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.calculator.ScheduleRow;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.EarlyRepaymentRequest;
import dev.nosurprise.mortgage.web.dto.StressRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CalculationServiceTest {

    @Mock
    private CalculationRepository repository;

    @InjectMocks
    private CalculationService service;

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private CalcRequest request() {
        return new CalcRequest(
                money("1000000"), money("12"), 1, "ANNUITY",
                null, List.of()
        );
    }

    @Test
    void createShouldSaveAndReturnDocument() {
        CalcRequest req = request();
        CalculationResult calcResult = new CalculationResult(
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"),
                List.of(new ScheduleRow(
                        1, money("88848.79"), money("78848.79"), money("10000.00"),
                        money("0.00"), money("921151.21"))),
                null
        );

        try (MockedStatic<MortgageCalculator> mocked = mockStatic(MortgageCalculator.class)) {
            mocked.when(() -> MortgageCalculator.calculate(any(LoanParams.class))).thenReturn(calcResult);
            when(repository.save(any(CalculationDocument.class))).thenAnswer(inv -> {
                CalculationDocument doc = inv.getArgument(0);
                doc.setId(UUID.randomUUID().toString());
                return doc;
            });

            CalculationDocument doc = service.create("user1", req);

            assertThat(doc.getUserId()).isEqualTo("user1");
            assertThat(doc.getAmount()).isEqualByComparingTo("1000000");
            assertThat(doc.getAnnualRate()).isEqualByComparingTo("12");
            assertThat(doc.getYears()).isEqualTo(1);
            assertThat(doc.getPaymentType()).isEqualTo("ANNUITY");
            assertThat(doc.getMonthlyPayment()).isEqualByComparingTo("88848.79");
            assertThat(doc.getCreatedAt()).isNotNull();
            assertThat(doc.getUpdatedAt()).isNotNull();
            verify(repository).save(any(CalculationDocument.class));
        }
    }

    @Test
    void getByIdShouldReturnDocumentWhenFound() {
        String calcId = "calc-1";
        String userId = "user1";
        CalculationDocument doc = new CalculationDocument(
                calcId, "offer-1", userId,
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );
        doc.setId("id-1");
        doc.setCreatedAt(Instant.now());
        doc.setUpdatedAt(Instant.now());

        when(repository.findByCalcIdAndUserId(calcId, userId)).thenReturn(Optional.of(doc));

        CalculationDocument found = service.getById(calcId, userId);

        assertThat(found.getCalcId()).isEqualTo(calcId);
        assertThat(found.getUserId()).isEqualTo(userId);
    }

    @Test
    void getByIdShouldThrowWhenNotFound() {
        when(repository.findByCalcIdAndUserId("calc-999", "user1")).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.getById("calc-999", "user1"))
                .isInstanceOf(CalcNotFoundException.class);
    }

    @Test
    void stressShouldReturnStressResult() {
        String calcId = "calc-1";
        String userId = "user1";
        CalculationDocument doc = new CalculationDocument(
                calcId, null, userId,
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );
        dev.nosurprise.mortgage.calculator.StressResult stressResult =
                new dev.nosurprise.mortgage.calculator.StressResult(
                        money("88848.79"), money("91000.00"),
                        money("66185.45"), money("70000.00"),
                        money("1066185.45"), money("1092000.00"), money("2"));

        try (MockedStatic<MortgageCalculator> mocked = mockStatic(MortgageCalculator.class)) {
            mocked.when(() -> MortgageCalculator.calculate(any(LoanParams.class))).thenReturn(
                    new CalculationResult(
                            money("88848.79"), money("1066185.45"), money("66185.45"),
                            money("1000000.00"), money("0.00"), List.of(), null));
            mocked.when(() -> MortgageCalculator.stressTest(any(LoanParams.class), any(BigDecimal.class)))
                    .thenReturn(stressResult);
            when(repository.findByCalcIdAndUserId(calcId, userId)).thenReturn(Optional.of(doc));

            dev.nosurprise.mortgage.calculator.StressResult result = service.stress(userId, calcId,
                    new StressRequest(money("2")));

            assertThat(result.baseMonthlyPayment()).isEqualByComparingTo("88848.79");
            assertThat(result.stressedMonthlyPayment()).isEqualByComparingTo("91000.00");
            assertThat(result.rateDelta()).isEqualByComparingTo("2");
        }
    }

    @Test
    void createWithEarlyRepaymentsShouldMapThem() {
        CalcRequest req = new CalcRequest(
                money("1000000"), money("12"), 1, "ANNUITY",
                null, List.of(new EarlyRepaymentRequest(3, money("100000"), "REDUCE_TERM", "ONE_TIME"))
        );
        CalculationResult calcResult = new CalculationResult(
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of(), null);

        try (MockedStatic<MortgageCalculator> mocked = mockStatic(MortgageCalculator.class)) {
            mocked.when(() -> MortgageCalculator.calculate(any(LoanParams.class))).thenReturn(calcResult);
            when(repository.save(any(CalculationDocument.class))).thenAnswer(inv -> inv.getArgument(0));

            service.create("user1", req);

            mocked.verify(() -> MortgageCalculator.calculate(org.mockito.ArgumentMatchers.argThat(params ->
                    params.earlyRepayments() != null
                            && params.earlyRepayments().size() == 1
                            && params.earlyRepayments().get(0).month() == 3
                            && params.earlyRepayments().get(0).amount().compareTo(money("100000")) == 0
                            && params.earlyRepayments().get(0).type() == EarlyRepaymentType.REDUCE_TERM
                            && params.earlyRepayments().get(0).mode() == EarlyRepaymentMode.ONE_TIME
            )));
        }
    }
}
