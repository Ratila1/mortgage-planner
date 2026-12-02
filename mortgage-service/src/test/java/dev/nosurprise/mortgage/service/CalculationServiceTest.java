package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentMode;
import dev.nosurprise.mortgage.calculator.EarlyRepaymentType;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.LoanSummary;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.calculator.ScheduleRow;
import dev.nosurprise.mortgage.calculator.StressRow;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.EarlyRepaymentRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CalculationServiceTest {

    @Mock
    private CalculationRepository repository;

    @Mock
    private MortgageCalculator calculator;

    @InjectMocks
    private CalculationService service;

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private CalcRequest request() {
        return new CalcRequest(money("1000000"), BigDecimal.ZERO, 12, money("12"),
                PaymentType.ANNUITY, null, List.of());
    }

    private CalculationResult result() {
        return new CalculationResult(
                new LoanSummary(money("88848.79"), money("66185.45"), money("1066185.45"), 12),
                List.of(new ScheduleRow(1, money("88848.79"), money("78848.79"),
                        money("10000.00"), money("0.00"), money("921151.21"))),
                null);
    }

    @Test
    void createShouldSaveAndReturnDocument() {
        CalcRequest req = request();
        when(calculator.calculate(any(LoanParams.class))).thenReturn(result());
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
        assertThat(doc.getTermMonths()).isEqualTo(12);
        assertThat(doc.getPaymentType()).isEqualTo("ANNUITY");
        assertThat(doc.getMonthlyPayment()).isEqualByComparingTo("88848.79");
        assertThat(doc.getCreatedAt()).isNotNull();
        assertThat(doc.getUpdatedAt()).isNotNull();
        verify(repository).save(any(CalculationDocument.class));
    }

    @Test
    void getByIdShouldReturnDocumentWhenFound() {
        String calcId = "calc-1";
        String userId = "user1";
        CalculationDocument doc = new CalculationDocument(
                calcId, "offer-1", userId,
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of());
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

        assertThatThrownBy(() -> service.getById("calc-999", "user1"))
                .isInstanceOf(CalcNotFoundException.class);
    }

    @Test
    void stressShouldCalculateAtRequestedRate() {
        CalculationDocument doc = new CalculationDocument(
                "calc-1", null, "user1",
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of());
        when(repository.findByCalcIdAndUserId("calc-1", "user1")).thenReturn(Optional.of(doc));
        when(calculator.calculate(any(LoanParams.class))).thenReturn(new CalculationResult(
                new LoanSummary(money("91000.00"), money("70000.00"), money("1092000.00"), 12),
                List.of(), null));

        StressRow stress = service.stress("user1", "calc-1", money("2"));

        assertThat(stress.delta()).isEqualByComparingTo("2");
        assertThat(stress.monthlyPayment()).isEqualByComparingTo("91000.00");
        assertThat(stress.overpayment()).isEqualByComparingTo("70000.00");
    }

    @Test
    void createWithEarlyRepaymentsShouldMapThem() {
        CalcRequest req = new CalcRequest(
                money("1000000"), BigDecimal.ZERO, 12, money("12"), PaymentType.ANNUITY, null,
                List.of(new EarlyRepaymentRequest(EarlyRepaymentType.ONE_TIME, 3,
                        null, null, null, money("100000"), EarlyRepaymentMode.REDUCE_TERM)));
        when(calculator.calculate(any(LoanParams.class))).thenReturn(result());
        when(repository.save(any(CalculationDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create("user1", req);

        org.mockito.ArgumentCaptor<LoanParams> paramsCaptor = org.mockito.ArgumentCaptor.forClass(LoanParams.class);
        verify(calculator).calculate(paramsCaptor.capture());
        assertThat(paramsCaptor.getValue().earlyRepayments()).hasSize(1);
        assertThat(paramsCaptor.getValue().earlyRepayments().get(0).month()).isEqualTo(3);
        assertThat(paramsCaptor.getValue().earlyRepayments().get(0).amount()).isEqualByComparingTo("100000");
        assertThat(paramsCaptor.getValue().earlyRepayments().get(0).type())
                .isEqualTo(EarlyRepaymentType.ONE_TIME);
        assertThat(paramsCaptor.getValue().earlyRepayments().get(0).mode())
                .isEqualTo(EarlyRepaymentMode.REDUCE_TERM);
    }
}
