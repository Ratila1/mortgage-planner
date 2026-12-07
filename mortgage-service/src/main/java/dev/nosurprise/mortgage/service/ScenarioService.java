package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.OutboxEvent;
import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.repository.ScenarioRepository;
import dev.nosurprise.mortgage.web.dto.CreateScenarioRequest;
import dev.nosurprise.mortgage.web.dto.UpdateScenarioRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Сервис сценариев ипотеки (§Этап C).
 * Сценарий — это набор параметров, переопределяющих базовый расчёт.
 */
@Service
public class ScenarioService {

    private final ScenarioRepository scenarioRepository;
    private final CalculationRepository calculationRepository;
    private final MortgageCalculator calculator;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;

    public ScenarioService(ScenarioRepository scenarioRepository,
                           CalculationRepository calculationRepository,
                           MortgageCalculator calculator,
                           OutboxService outboxService,
                           ObjectMapper objectMapper) {
        this.scenarioRepository = scenarioRepository;
        this.calculationRepository = calculationRepository;
        this.calculator = calculator;
        this.outboxService = outboxService;
        this.objectMapper = objectMapper;
    }

    /**
     * Создаёт сценарий на базе расчёта.
     */
    @Transactional
    public ScenarioDocument create(String userId, String calcId, CreateScenarioRequest request) {
        CalculationDocument calc = calculationRepository.findByCalcIdAndUserId(calcId, userId)
                .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + calcId));

        String scenarioId = UUID.randomUUID().toString();
        ScenarioDocument scenario = new ScenarioDocument(scenarioId, calcId, userId, request.name());
        scenario.setDescription(request.description());

        // Применяем переопределения
        if (request.amount() != null) scenario.setAmount(request.amount());
        if (request.annualRate() != null) scenario.setAnnualRate(request.annualRate());
        if (request.years() != null) scenario.setYears(request.years());
        if (request.paymentType() != null) scenario.setPaymentType(request.paymentType());

        recalculate(scenario, calc);
        return scenarioRepository.save(scenario);
    }

    /**
     * Обновляет сценарий и пересчитывает.
     */
    @Transactional
    public ScenarioDocument update(String userId, String scenarioId, UpdateScenarioRequest request) {
        ScenarioDocument scenario = scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + scenarioId));

        if (request.name() != null) scenario.setName(request.name());
        if (request.description() != null) scenario.setDescription(request.description());
        if (request.amount() != null) scenario.setAmount(request.amount());
        if (request.annualRate() != null) scenario.setAnnualRate(request.annualRate());
        if (request.years() != null) scenario.setYears(request.years());
        if (request.paymentType() != null) scenario.setPaymentType(request.paymentType());

        CalculationDocument calc = calculationRepository.findByCalcId(scenario.getCalcId())
                .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + scenario.getCalcId()));

        recalculate(scenario, calc);
        scenario.setUpdatedAt(Instant.now());
        return scenarioRepository.save(scenario);
    }

    /**
     * Удаляет сценарий.
     */
    @Transactional
    public void delete(String userId, String scenarioId) {
        ScenarioDocument scenario = scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + scenarioId));
        scenarioRepository.delete(scenario);
    }

    /**
     * Список сценариев пользователя с пагинацией.
     */
    public Page<ScenarioDocument> listByUser(String userId, Pageable pageable) {
        return scenarioRepository.findByUserId(userId, pageable);
    }

    /**
     * Получить сценарий по ID и пользователю.
     */
    public Optional<ScenarioDocument> getByIdAndUser(String scenarioId, String userId) {
        return scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId);
    }

    /**
     * Список сценариев пользователя (без пагинации).
     */
    public List<ScenarioDocument> listByUser(String userId) {
        return scenarioRepository.findByUserId(userId);
    }

    /**
     * Сравнение нескольких сценариев.
     */
    public List<ScenarioDocument> compare(String userId, List<String> scenarioIds) {
        if (scenarioIds == null || scenarioIds.isEmpty()) {
            return List.of();
        }
        return scenarioIds.stream()
                .map(scenarioId -> scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * Пересчёт сценария при изменении ставки оффера (вызывается из consumer).
     */
    @Transactional
    public void recalculateForOfferRateChange(String calcId, BigDecimal oldRate, BigDecimal newRate) {
        List<ScenarioDocument> scenarios = scenarioRepository.findByCalcId(calcId);
        if (scenarios.isEmpty()) {
            return;
        }

        CalculationDocument calc = calculationRepository.findByCalcId(calcId)
                .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + calcId));

        List<ScenarioDocument> toSave = new ArrayList<>(scenarios.size());
        for (ScenarioDocument scenario : scenarios) {
            // Пересчитываем с новой ставкой (если сценарий не переопределил ставку)
            BigDecimal effectiveRate = scenario.getAnnualRate() != null ? scenario.getAnnualRate() : newRate;
            LoanParams params = new LoanParams(
                    calc.getAmount(), effectiveRate, calc.getYears(),
                    PaymentType.valueOf(calc.getPaymentType()),
                    List.of()
            );
            CalculationResult result = MortgageCalculator.calculate(params);

            scenario.setMonthlyPayment(result.monthlyPayment());
            scenario.setTotalPayment(result.totalPayment());
            scenario.setTotalInterest(result.totalInterest());
            scenario.setTotalOverpayment(result.totalInterest());
            scenario.setUpdatedAt(Instant.now());

            // Публикуем событие в outbox для notification-service
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("eventId", UUID.randomUUID().toString());
                payload.put("occurredAt", Instant.now().toString());
                payload.put("schemaVersion", 1);
                payload.put("scenarioId", scenario.getScenarioId());
                payload.put("calcId", calc.getCalcId());
                payload.put("userId", scenario.getUserId());
                payload.put("oldRate", oldRate);
                payload.put("newRate", newRate);
                payload.put("oldMonthlyPayment", scenario.getMonthlyPayment() != null ? scenario.getMonthlyPayment() : result.monthlyPayment());
                payload.put("newMonthlyPayment", result.monthlyPayment());
                payload.put("oldOverpayment", scenario.getTotalOverpayment() != null ? scenario.getTotalOverpayment() : result.totalInterest());
                payload.put("newOverpayment", result.totalInterest());

                outboxService.save(new OutboxEvent(
                        UUID.randomUUID().toString(),
                        "scenario.recalculated",
                        objectMapper.writeValueAsString(payload),
                        1,
                        Instant.now()
                ));
            } catch (Exception ex) {
                throw new IllegalStateException("Failed to build scenario.recalculated payload", ex);
            }

            toSave.add(scenario);
        }

        scenarioRepository.saveAll(toSave);
    }

    private void recalculate(ScenarioDocument scenario, CalculationDocument calc) {
        BigDecimal effectiveAmount = scenario.getAmount() != null ? scenario.getAmount() : calc.getAmount();
        BigDecimal effectiveRate = scenario.getAnnualRate() != null ? scenario.getAnnualRate() : calc.getAnnualRate();
        int effectiveYears = scenario.getYears() != null ? scenario.getYears() : calc.getYears();
        String effectivePaymentType = scenario.getPaymentType() != null ? scenario.getPaymentType() : calc.getPaymentType();

        LoanParams params = new LoanParams(
                effectiveAmount, effectiveRate, effectiveYears,
                PaymentType.valueOf(effectivePaymentType),
                List.of()
        );
        CalculationResult result = calculator.calculate(params);

        scenario.setMonthlyPayment(result.monthlyPayment());
        scenario.setTotalPayment(result.totalPayment());
        scenario.setTotalInterest(result.totalInterest());
        scenario.setTotalOverpayment(result.totalInterest());
    }
}
