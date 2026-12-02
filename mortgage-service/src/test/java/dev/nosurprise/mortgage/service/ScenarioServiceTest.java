package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.LoanSummary;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.OutboxEvent;
import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.repository.ScenarioRepository;
import dev.nosurprise.mortgage.web.dto.CreateScenarioRequest;
import dev.nosurprise.mortgage.web.dto.UpdateScenarioRequest;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScenarioServiceTest {

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    @Mock
    private ScenarioRepository scenarioRepository;

    @Mock
    private CalculationRepository calculationRepository;

    @Mock
    private MortgageCalculator calculator;

    @Mock
    private OutboxService outboxService;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private ScenarioService service;

    @Test
    void createShouldCalculateAndSaveScenario() {
        String userId = "user1";
        String calcId = "calc-1";
        CreateScenarioRequest request = new CreateScenarioRequest(
                "My scenario", null, money("500000"), money("10"), 1, "ANNUITY");

        CalculationDocument calc = new CalculationDocument(
                calcId, null, userId,
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );

        CalculationResult result = new CalculationResult(
                new LoanSummary(money("44424.40"), money("33093.20"), money("533093.20"), 12),
                List.of(), null
        );

        when(calculationRepository.findByCalcIdAndUserId(calcId, userId)).thenReturn(Optional.of(calc));
        when(calculator.calculate(any())).thenReturn(result);
        when(scenarioRepository.save(any(ScenarioDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        ScenarioDocument scenario = service.create(userId, calcId, request);

        assertThat(scenario.getCalcId()).isEqualTo(calcId);
        assertThat(scenario.getUserId()).isEqualTo(userId);
        assertThat(scenario.getName()).isEqualTo("My scenario");
        assertThat(scenario.getAmount()).isEqualByComparingTo("500000");
        assertThat(scenario.getMonthlyPayment()).isEqualByComparingTo("44424.40");
        verify(scenarioRepository).save(any(ScenarioDocument.class));
    }

    @Test
    void rateChangeUsesNewRateAndPublishesPreviousValues() throws Exception {
        String calcId = "calc-1";
        CalculationDocument calc = new CalculationDocument(
                calcId, "offer-1", "user-1",
                money("1000000"), money("12"), 1, "ANNUITY",
                money("88848.79"), money("1066185.45"), money("66185.45"),
                money("1000000.00"), money("0.00"), List.of()
        );
        ScenarioDocument scenario = new ScenarioDocument("scenario-1", calcId, "user-1", "Test");
        scenario.setAnnualRate(money("12"));
        scenario.setMonthlyPayment(money("88848.79"));
        scenario.setTotalOverpayment(money("66185.45"));
        CalculationResult newResult = new CalculationResult(
                new LoanSummary(money("90000.00"), money("80000.00"), money("1080000.00"), 12),
                List.of(), null
        );

        when(scenarioRepository.findByCalcId(calcId)).thenReturn(List.of(scenario));
        when(calculationRepository.findByCalcId(calcId)).thenReturn(java.util.Optional.of(calc));
        when(calculator.calculate(any())).thenReturn(newResult);
        when(objectMapper.writeValueAsString(any()))
                .thenAnswer(invocation -> new ObjectMapper().writeValueAsString(invocation.getArgument(0)));

        service.recalculateForOfferRateChange(calcId, money("12"), money("13"));

        assertThat(scenario.getAnnualRate()).isEqualByComparingTo("13");
        assertThat(scenario.getMonthlyPayment()).isEqualByComparingTo("90000");
        var eventCaptor = forClass(OutboxEvent.class);
        verify(outboxService).save(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getPayload())
                .contains("\"oldMonthlyPayment\":88848.79")
                .contains("\"oldOverpayment\":66185.45")
                .contains("\"newMonthlyPayment\":90000.00");
    }

    @Test
    void getByIdAndUserShouldReturnScenarioWhenFound() {
        String scenarioId = "scenario-1";
        String userId = "user1";
        ScenarioDocument scenario = new ScenarioDocument(scenarioId, "calc-1", userId, "Test");
        scenario.setId(UUID.randomUUID().toString());

        when(scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)).thenReturn(Optional.of(scenario));

        Optional<ScenarioDocument> found = service.getByIdAndUser(scenarioId, userId);

        assertThat(found).isPresent();
        assertThat(found.get().getScenarioId()).isEqualTo(scenarioId);
    }

    @Test
    void getByIdAndUserShouldReturnEmptyWhenNotFound() {
        when(scenarioRepository.findByScenarioIdAndUserId("unknown", "user1")).thenReturn(Optional.empty());

        Optional<ScenarioDocument> found = service.getByIdAndUser("unknown", "user1");

        assertThat(found).isEmpty();
    }

    @Test
    void listByUserShouldReturnPage() {
        String userId = "user1";
        ScenarioDocument scenario = new ScenarioDocument("scenario-1", "calc-1", userId, "Test");
        Page<ScenarioDocument> page = new PageImpl<>(List.of(scenario), PageRequest.of(0, 20), 1);

        when(scenarioRepository.findByUserId(anyString(), any(org.springframework.data.domain.Pageable.class))).thenReturn(page);

        Page<ScenarioDocument> result = service.listByUser(userId, PageRequest.of(0, 20));

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getScenarioId()).isEqualTo("scenario-1");
    }

    @Test
    void compareShouldReturnScenariosForUser() {
        String userId = "user1";
        ScenarioDocument s1 = new ScenarioDocument("s1", "calc-1", userId, "One");
        ScenarioDocument s2 = new ScenarioDocument("s2", "calc-1", userId, "Two");

        when(scenarioRepository.findByScenarioIdAndUserId("s1", userId)).thenReturn(Optional.of(s1));
        when(scenarioRepository.findByScenarioIdAndUserId("s2", userId)).thenReturn(Optional.of(s2));

        List<ScenarioDocument> result = service.compare(userId, List.of("s1", "s2"));

        assertThat(result).hasSize(2);
    }

    @Test
    void deleteShouldRemoveScenario() {
        String userId = "user1";
        String scenarioId = "scenario-1";
        ScenarioDocument scenario = new ScenarioDocument(scenarioId, "calc-1", userId, "Test");

        when(scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)).thenReturn(java.util.Optional.of(scenario));

        service.delete(userId, scenarioId);

        verify(scenarioRepository).delete(scenario);
    }
}
