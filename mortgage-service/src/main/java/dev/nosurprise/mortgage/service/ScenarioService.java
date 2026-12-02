package dev.nosurprise.mortgage.service;

import dev.nosurprise.common.event.ExportPdfRequested;
import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.OutboxEvent;
import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.repository.ScenarioRepository;
import dev.nosurprise.mortgage.web.dto.CreateScenarioFromParamsRequest;
import dev.nosurprise.mortgage.web.dto.CreateScenarioRequest;
import dev.nosurprise.mortgage.web.dto.UpdateScenarioRequest;
import dev.nosurprise.mortgage.web.CalcRequestMapper;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import tools.jackson.databind.ObjectMapper;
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
    private final CalculationService calculationService;
    private final MortgageCalculator calculator;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;

    public ScenarioService(ScenarioRepository scenarioRepository,
                           CalculationRepository calculationRepository,
                           CalculationService calculationService,
                           MortgageCalculator calculator,
                           OutboxService outboxService,
                           ObjectMapper objectMapper) {
        this.scenarioRepository = scenarioRepository;
        this.calculationRepository = calculationRepository;
        this.calculationService = calculationService;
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
        scenario.setOfferId(calc.getOfferId());
        scenario.setPrice(calc.getPrice());
        scenario.setDownPayment(calc.getDownPayment());
        scenario.setTermMonths(calc.getTermMonths());
        scenario.setEarlyRepayments(List.of());

        // Применяем переопределения
        if (request.amount() != null) scenario.setAmount(request.amount());
        if (request.annualRate() != null) scenario.setAnnualRate(request.annualRate());
        if (request.years() != null) scenario.setYears(request.years());
        if (request.paymentType() != null) scenario.setPaymentType(request.paymentType());

        recalculate(scenario, calc);
        scenario.setActualTermMonths(calc.getActualTermMonths());
        return scenarioRepository.save(scenario);
    }

    /**
     * Создаёт сценарий из полных параметров калькулятора (POST /api/scenarios).
     * Расчёт выполняется и сохраняется, сценарий ссылается на его calcId.
     */
    @Transactional
    public ScenarioDocument createFromParams(String userId, String name, CalcRequest request, String offerId) {
        CalcRequest calcRequest = new CalcRequest(request.price(), request.downPayment(), request.termMonths(),
                request.annualRate(), request.type(), offerId, request.earlyRepayments());
        CalculationDocument calc = calculationService.create(userId, calcRequest);

        ScenarioDocument scenario = new ScenarioDocument(
                UUID.randomUUID().toString(), calc.getCalcId(), userId, name);
        scenario.setOfferId(offerId);
        scenario.setPrice(calc.getPrice());
        scenario.setDownPayment(calc.getDownPayment());
        scenario.setTermMonths(calc.getTermMonths());
        scenario.setEarlyRepayments(CalcRequestMapper.toParams(request).earlyRepayments());
        scenario.setAmount(calc.getAmount());
        scenario.setAnnualRate(calc.getAnnualRate());
        scenario.setYears(calc.getYears());
        scenario.setPaymentType(calc.getPaymentType());
        scenario.setMonthlyPayment(calc.getMonthlyPayment());
        scenario.setTotalPayment(calc.getTotalPayment());
        scenario.setTotalInterest(calc.getTotalInterest());
        scenario.setTotalOverpayment(calc.getTotalInterest());
        scenario.setActualTermMonths(calc.getActualTermMonths());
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
     * Публикует событие export.pdf.requested в outbox: pdf-service асинхронно сгенерирует
     * PDF для сценария (GridFS) и опубликует событие pdf.ready для уведомления пользователя.
     * Сценарий проверяется на принадлежность пользователю (404 иначе).
     */
    public void requestExport(String userId, String scenarioId) {
        ScenarioDocument scenario = scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + scenarioId));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", UUID.randomUUID().toString());
        payload.put("occurredAt", Instant.now().toString());
        payload.put("schemaVersion", ExportPdfRequested.SCHEMA_VERSION);
        payload.put("ownerId", userId);
        payload.put("ownerType", "scenario");
        payload.put("template", "scenario");
        payload.put("dataRef", scenario.getScenarioId());
        payload.put("fileName", "scenario-" + scenario.getScenarioId() + ".pdf");
        payload.put("scenarioId", scenario.getScenarioId());
        payload.put("calcId", scenario.getCalcId());
        outboxService.save("export.pdf.requested", objectMapper.writeValueAsString(payload),
                ExportPdfRequested.SCHEMA_VERSION, Instant.now());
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
            BigDecimal scenarioRate = scenario.getAnnualRate();
            boolean followsOfferRate = scenarioRate == null || scenarioRate.compareTo(oldRate) == 0;
            if (!followsOfferRate) {
                continue;
            }
            BigDecimal oldMonthlyPayment = scenario.getMonthlyPayment();
            BigDecimal oldOverpayment = scenario.getTotalOverpayment();
            BigDecimal effectiveRate = newRate;
            int termMonths = calc.getTermMonths() > 0 ? calc.getTermMonths() : calc.getYears() * 12;
            LoanParams params = new LoanParams(calc.getAmount(), BigDecimal.ZERO, termMonths, effectiveRate,
                    PaymentType.valueOf(calc.getPaymentType()), List.of());
            CalculationResult result = calculator.calculate(params);

            if (scenarioRate != null) {
                scenario.setAnnualRate(newRate);
            }
            scenario.setMonthlyPayment(result.summary().monthlyPayment());
            scenario.setTotalPayment(result.summary().totalPaid());
            scenario.setTotalInterest(result.summary().overpayment());
            scenario.setTotalOverpayment(result.summary().overpayment());
            scenario.setActualTermMonths(result.summary().termMonths());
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
                payload.put("oldMonthlyPayment", oldMonthlyPayment != null ? oldMonthlyPayment : result.summary().monthlyPayment());
                payload.put("newMonthlyPayment", result.summary().monthlyPayment());
                payload.put("oldOverpayment", oldOverpayment != null ? oldOverpayment : result.summary().overpayment());
                payload.put("newOverpayment", result.summary().overpayment());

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
        int baseTermMonths = calc.getTermMonths() > 0 ? calc.getTermMonths() : calc.getYears() * 12;
        int effectiveTermMonths = scenario.getYears() != null ? scenario.getYears() * 12 : baseTermMonths;
        String effectivePaymentType = scenario.getPaymentType() != null ? scenario.getPaymentType() : calc.getPaymentType();

        LoanParams params = new LoanParams(
                effectiveAmount, BigDecimal.ZERO, effectiveTermMonths, effectiveRate,
                PaymentType.valueOf(effectivePaymentType),
                List.of()
        );
        CalculationResult result = calculator.calculate(params);

        scenario.setMonthlyPayment(result.summary().monthlyPayment());
        scenario.setTotalPayment(result.summary().totalPaid());
        scenario.setTotalInterest(result.summary().overpayment());
        scenario.setTotalOverpayment(result.summary().overpayment());
        scenario.setActualTermMonths(result.summary().termMonths());
    }
}
