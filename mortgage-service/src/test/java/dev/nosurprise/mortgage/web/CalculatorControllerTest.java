package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.service.CalculationService;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.CalcResponse;
import dev.nosurprise.mortgage.web.dto.StressRequest;
import dev.nosurprise.mortgage.web.dto.StressResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.util.List;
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

    @Test
    void createCalculationShouldReturnCalcResponse() {
        CalculationDocument doc = new CalculationDocument(
                "calc-1", null, "user1",
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );
        doc.setId(UUID.randomUUID().toString());

        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(service.create(anyString(), any(CalcRequest.class))).thenReturn(doc);

        CalculatorController controller = new CalculatorController(service, repository);
        CalcRequest request = new CalcRequest(
                money("1000000"), money("12"), 1, "ANNUITY", null, List.of());

        ResponseEntity<CalcResponse> response = controller.calculate(jwt(), request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().calcId()).isEqualTo("calc-1");
        assertThat(response.getBody().monthlyPayment()).isEqualByComparingTo("88848.79");
    }

    @Test
    void getCalculationShouldReturnCalcResponse() {
        CalculationDocument doc = new CalculationDocument(
                "calc-1", null, "user1",
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );

        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(service.getById("calc-1", "user1")).thenReturn(doc);

        CalculatorController controller = new CalculatorController(service, repository);

        ResponseEntity<CalcResponse> response = controller.getCalculation("calc-1", jwt());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().calcId()).isEqualTo("calc-1");
    }

    @Test
    void stressShouldReturnStressResponse() {
        dev.nosurprise.mortgage.calculator.StressResult stressResult =
                new dev.nosurprise.mortgage.calculator.StressResult(
                        money("88848.79"), money("91000.00"),
                        money("66185.45"), money("70000.00"),
                        money("1066185.45"), money("1092000.00"), money("2"));

        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(service.stress(anyString(), anyString(), any(StressRequest.class))).thenReturn(stressResult);

        CalculatorController controller = new CalculatorController(service, repository);
        StressRequest request = new StressRequest(money("2"));

        ResponseEntity<StressResponse> response = controller.stressForCalc("calc-1", jwt(), request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().baseMonthlyPayment()).isEqualByComparingTo("88848.79");
        assertThat(response.getBody().rateDelta()).isEqualByComparingTo("2");
    }

    @Test
    void listCalculationsShouldReturnPage() {
        CalculationDocument doc = new CalculationDocument(
                "calc-1", null, "user1",
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );
        Page<CalculationDocument> page = new PageImpl<>(List.of(doc), PageRequest.of(0, 20), 1);

        CalculationService service = mock(CalculationService.class);
        CalculationRepository repository = mock(CalculationRepository.class);
        when(repository.findByUserId(anyString(), any())).thenReturn(page);

        CalculatorController controller = new CalculatorController(service, repository);

        Page<CalcResponse> response = controller.listCalculations(jwt(), PageRequest.of(0, 20));

        assertThat(response.getContent()).isNotEmpty();
        assertThat(response.getContent().get(0).calcId()).isEqualTo("calc-1");
    }
}
