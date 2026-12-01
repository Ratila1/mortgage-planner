package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.repository.ScenarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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

    public ScenarioService(ScenarioRepository scenarioRepository,
                           CalculationRepository calculationRepository,
                           MortgageCalculator calculator,
                           OutboxService outboxService) {
        this.scenarioRepository = scenarioRepository;
        this.calculationRepository = calculationRepository;
        this.calculator = calculator;
        this.outboxService = outboxService;
    }

    /**
     * Создаёт сценарий на базе расчёта.
     */
    @Transactional
    public ScenarioDocument create(String userId, String calcId, dev.nosurprise.mortgage.web.dto.CreateScenarioRequest request) {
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
    public ScenarioDocument update(String userId, String scenarioId, dev.nosurprise.mortgage.web.dto.UpdateScenarioRequest request) {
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
        // TODO: опубликовать событие ScenarioDeleted в outbox
    }

    /**
     * Список сценариев пользователя.
     */
    public List<ScenarioDocument> listByUser(String userId) {
        return scenarioRepository.findByUserId(userId);
    }

    /**
     * Сравнение нескольких сценариев.
     */
    public List<ScenarioDocument> compare(String userId, List<String> scenarioIds) {
        return scenarioRepository.findByUserIdAndCalcId(userId, scenarioIds.get(0))
                .stream()
                .filter(s -> scenarioIds.contains(s.getScenarioId()))
                .toList();
    }

    /**
     * Пересчёт сценария при изменении ставки оффера (вызывается из consumer).
     */
    @Transactional
    public void recalculateForOfferRateChange(String calcId, BigDecimal oldRate, BigDecimal newRate) {
        List<ScenarioDocument> scenarios = scenarioRepository.findByCalcId(calcId);
        for (ScenarioDocument scenario : scenarios) {
            CalculationDocument calc = calculationRepository.findByCalcId(calcId)
                    .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + calcId));

            // Пересчитываем с новой ставкой (если сценарий не переопределил ставку)
            BigDecimal effectiveRate = scenario.getAnnualRate() != null ? scenario.getAnnualRate() : newRate;
            LoanParams params = new dev.nosurprise.mortgage.calculator.LoanParams(
                    calc.getAmount(), effectiveRate, calc.getYears(),
                    dev.nosurprise.mortgage.calculator.PaymentType.valueOf(calc.getPaymentType()),
                    List.of()
            );
            CalculationResult result = dev.nosurprise.mortgage.calculator.MortgageCalculator.calculate(params);

            BigDecimal oldMonthly = scenario.getMonthlyPayment();
            BigDecimal oldOverpayment = scenario.getTotalOverpayment();

            scenario.setMonthlyPayment(result.monthlyPayment());
            scenario.setTotalPayment(result.totalPayment());
            scenario.setTotalInterest(result.totalInterest());
            scenario.setTotalOverpayment(result.totalInterest());
            scenario.setUpdatedAt(Instant.now());

            scenarioRepository.save(scenario);

            // Публикуем событие в outbox для notification-service
            outboxService.save(new dev.nosurprise.mortgage.domain.OutboxEvent(
                    UUID.randomUUID().toString(),
                    "scenario.recalculated",
                    buildScenarioRecalculatedPayload(scenario, calc.getCalcId(), oldRate, newRate,
                            oldMonthly, result.monthlyPayment(), oldOverpayment, result.totalInterest()),
                    1, Instant.now()
            ));
        }
    }

    private void recalculate(ScenarioDocument scenario, CalculationDocument calc) {
        BigDecimal effectiveAmount = scenario.getAmount() != null ? scenario.getAmount() : calc.getAmount();
        BigDecimal effectiveRate = scenario.getAnnualRate() != null ? scenario.getAnnualRate() : calc.getAnnualRate();
        int effectiveYears = scenario.getYears() != null ? scenario.getYears() : calc.getYears();
        String effectivePaymentType = scenario.getPaymentType() != null ? scenario.getPaymentType() : calc.getPaymentType();

        dev.nosurprise.mortgage.calculator.LoanParams params = new dev.nosurprise.mortgage.calculator.LoanParams(
                effectiveAmount, effectiveRate, effectiveYears,
                dev.nosurprise.mortgage.calculator.PaymentType.valueOf(effectivePaymentType),
                List.of()
        );
        CalculationResult result = calculator.calculate(params);

        scenario.setMonthlyPayment(result.monthlyPayment());
        scenario.setTotalPayment(result.totalPayment());
        scenario.setTotalInterest(result.totalInterest());
        scenario.setTotalOverpayment(result.totalInterest());
    }

    private String buildScenarioRecalculatedPayload(ScenarioDocument scenario, String calcId,
                                                     BigDecimal oldRate, BigDecimal newRate,
                                                     BigDecimal oldMonthly, BigDecimal newMonthly,
                                                     BigDecimal oldOverpayment, BigDecimal newOverpayment) {
        return String.format(
                "{\"eventId\":\"%s\",\"occurredAt\":\"%s\",\"schemaVersion\":1," +
                "\"scenarioId\":\"%s\",\"calcId\":\"%s\",\"userId\":\"%s\"," +
                "\"oldRate\":%s,\"newRate\":%s,\"oldMonthlyPayment\":%s,\"newMonthlyPayment\":%s," +
                "\"oldOverpayment\":%s,\"newOverpayment\":%s}",
                UUID.randomUUID(), Instant.now(), scenario.getScenarioId(), calcId, scenario.getUserId(),
                oldRate, newRate, oldMonthly, newMonthly, oldOverpayment, newOverpayment
        );
    }
}