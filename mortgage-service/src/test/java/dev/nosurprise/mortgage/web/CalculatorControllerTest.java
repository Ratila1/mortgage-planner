package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.calculator.StressRow;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.service.CalculationService;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.CalcResponse;
import dev.nosurprise.mortgage.web.dto.StressResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CalculatorControllerTest {

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private Jwt jwt() {
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn("user1");
        return jwt;
    }

    private CalculationDocument calculation() {
        CalculationDocument doc = new CalculationDocument(
                "calc-1", null, "user1",
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of());
        doc.setId(UUID.randomUUID().toString());
        return doc;
    }

    @Test
    void createCalculationShouldReturnCalcResponse() {
        CalculationDocument doc = calculation();
        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(service.create(anyString(), any(CalcRequest.class))).thenReturn(doc);
        CalculatorController controller = new CalculatorController(service, repository);

        CalcRequest request = new CalcRequest(money("1000000"), BigDecimal.ZERO, 12,
                money("12"), PaymentType.ANNUITY, null, List.of());
        CalcResponse response = controller.calculate(jwt(), request);

        assertThat(response.calcId()).isEqualTo("calc-1");
        assertThat(response.monthlyPayment()).isEqualTo("88848.79");
    }

    @Test
    void getCalculationShouldReturnCalcResponse() {
        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(service.getById("calc-1", "user1")).thenReturn(calculation());
        CalculatorController controller = new CalculatorController(service, repository);

        CalcResponse response = controller.getCalculation("calc-1", jwt());

        assertThat(response.calcId()).isEqualTo("calc-1");
    }

    @Test
    void stressShouldReturnStressResponse() {
        StressRow stressRow = new StressRow(money("2"), money("91000.00"), money("70000.00"));
        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(service.stress(anyString(), anyString(), any(BigDecimal.class))).thenReturn(stressRow);
        CalculatorController controller = new CalculatorController(service, repository);

        StressResponse response = controller.stressForCalc(
                "calc-1", jwt(), Map.of("rateDelta", money("2")));

        assertThat(response.monthlyPayment()).isEqualTo("91000.00");
        assertThat(response.overpayment()).isEqualTo("70000.00");
        assertThat(response.delta()).isEqualByComparingTo("2");
    }

    @Test
    void listCalculationsShouldReturnPage() {
        CalculationDocument doc = calculation();
        Page<CalculationDocument> page = new PageImpl<>(List.of(doc), PageRequest.of(0, 20), 1);
        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(repository.findByUserId(anyString(), any())).thenReturn(page);
        CalculatorController controller = new CalculatorController(service, repository);

        Page<CalcResponse> response = controller.listCalculations(
                jwt(), PageRequest.of(0, 20));

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getContent().get(0).calcId()).isEqualTo("calc-1");
    }
}
