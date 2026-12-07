package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.StressResult;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.ScheduleRowDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Сервис расчётов ипотеки (§Этап C).
 * Обёртка над библиотекой калькулятора + сохранение в MongoDB.
 */
@Service
public class CalculationService {

    private final CalculationRepository repository;
    private final MortgageCalculator calculator;

    public CalculationService(CalculationRepository repository, MortgageCalculator calculator) {
        this.repository = repository;
        this.calculator = calculator;
    }

    /**
     * Создаёт новый расчёт и сохраняет в MongoDB.
     */
    @Transactional
    public CalculationDocument create(String userId, dev.nosurprise.mortgage.web.dto.CalcRequest request) {
        LoanParams params = toLoanParams(request);
        CalculationResult result = calculator.calculate(params);

        String calcId = UUID.randomUUID().toString();
        List<ScheduleRowDocument> scheduleDocs = result.schedule().stream()
                .map(r -> new ScheduleRowDocument(
                        r.month(), r.payment(), r.principal(), r.interest(),
                        r.earlyRepayment(), r.remainingBalance()))
                .collect(Collectors.toList());

        CalculationDocument doc = new CalculationDocument(
                calcId, request.offerId(), userId,
                params.amount(), params.annualRate(), params.years(), params.paymentType().name(),
                result.monthlyPayment(), result.totalPayment(), result.totalInterest(),
                result.totalPrincipal(), result.totalEarlyRepayment(),
                scheduleDocs
        );

        return repository.save(doc);
    }

    /**
     * Получает расчёт по calcId (только владелец).
     */
    public CalculationDocument getById(String calcId, String userId) {
        return repository.findByCalcIdAndUserId(calcId, userId)
                .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + calcId));
    }

    /**
     * Стресс-тест: пересчёт при повышении ставки.
     */
    public dev.nosurprise.mortgage.calculator.StressResult stress(String userId, String calcId,
                                                                   dev.nosurprise.mortgage.web.dto.StressRequest request) {
        CalculationDocument doc = getById(calcId, userId);
        LoanParams baseParams = toLoanParams(doc);
        BigDecimal delta = request.rateDelta();
        return MortgageCalculator.stressTest(baseParams, delta);
    }

    private LoanParams toLoanParams(dev.nosurprise.mortgage.web.dto.CalcRequest request) {
        return new dev.nosurprise.mortgage.calculator.LoanParams(
                request.amount(), request.annualRate(), request.years(),
                dev.nosurprise.mortgage.calculator.PaymentType.valueOf(request.paymentType()),
                request.earlyRepayments() == null ? List.of() : request.earlyRepayments().stream()
                        .map(er -> new dev.nosurprise.mortgage.calculator.EarlyRepayment(
                                er.month(), er.amount(),
                                dev.nosurprise.mortgage.calculator.EarlyRepaymentType.valueOf(er.type()),
                                dev.nosurprise.mortgage.calculator.EarlyRepaymentMode.valueOf(er.mode())))
                        .toList()
        );
    }

    private LoanParams toLoanParams(CalculationDocument doc) {
        return new dev.nosurprise.mortgage.calculator.LoanParams(
                doc.getAmount(), doc.getAnnualRate(), doc.getYears(),
                dev.nosurprise.mortgage.calculator.PaymentType.valueOf(doc.getPaymentType()),
                List.of()
        );
    }
}