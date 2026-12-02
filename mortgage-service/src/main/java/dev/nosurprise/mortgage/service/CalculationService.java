package dev.nosurprise.mortgage.service;

import dev.nosurprise.common.Money;
import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.InvalidCalculationException;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.calculator.StressRow;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.ScheduleRowDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.web.CalcRequestMapper;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.StressRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Сервис расчётов ипотеки (§5, §6.2).
 * Обёртка над чистым ядром калькулятора + сохранение в MongoDB.
 */
@Service
public class CalculationService {

    /** TTL анонимных расчётов (§6.2). */
    static final Duration ANONYMOUS_TTL = Duration.ofDays(7);

    private final CalculationRepository repository;
    private final MortgageCalculator calculator;

    public CalculationService(CalculationRepository repository, MortgageCalculator calculator) {
        this.repository = repository;
        this.calculator = calculator;
    }

    /**
     * Создаёт новый расчёт и сохраняет в MongoDB.
     * Анонимный расчёт получает userId = null и expireAt = now + 7 дней.
     */
    @Transactional
    public CalculationDocument create(String userId, CalcRequest request) {
        LoanParams params = CalcRequestMapper.toParams(request);
        CalculationResult result = calculator.calculate(params);

        String calcId = UUID.randomUUID().toString();
        BigDecimal totalEarly = result.schedule().stream()
                .map(r -> r.earlyRepayment() == null ? BigDecimal.ZERO : r.earlyRepayment())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ScheduleRowDocument> scheduleDocs = result.schedule().stream()
                .map(r -> new ScheduleRowDocument(
                        r.month(), r.payment(), r.principal(), r.interest(),
                        r.earlyRepayment(), r.balance()))
                .collect(Collectors.toList());

        CalculationDocument doc = new CalculationDocument(
                calcId, request.offerId(), userId,
                Money.round(params.loanAmount()), params.annualRate(), yearsOf(params.termMonths()),
                params.type().name(),
                result.summary().monthlyPayment(), result.summary().totalPaid(),
                result.summary().overpayment(), Money.round(params.loanAmount()),
                Money.round(totalEarly), scheduleDocs
        );
        doc.setPrice(params.price());
        doc.setDownPayment(params.downPayment());
        doc.setTermMonths(params.termMonths());
        doc.setActualTermMonths(result.summary().termMonths());
        if (result.savings() != null) {
            doc.setSavingsOverpaymentSaved(result.savings().overpaymentSaved());
            doc.setSavingsMonthsSaved(result.savings().monthsSaved());
        }
        doc.setExpireAt(userId == null ? Instant.now().plus(ANONYMOUS_TTL) : null);

        return repository.save(doc);
    }

    /**
     * Получает расчёт по calcId.
     * Для авторизованного пользователя проверяется владелец; анонимный расчёт читается по calcId.
     */
    public CalculationDocument getById(String calcId, String userId) {
        if (userId == null) {
            return repository.findByCalcId(calcId)
                    .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + calcId));
        }
        return repository.findByCalcIdAndUserId(calcId, userId)
                .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + calcId));
    }

    /**
     * Публичный стресс-тест (§5): базовые параметры + delta/deltas.
     * Ничего не сохраняет в Mongo.
     */
    public List<StressRow> stress(StressRequest request) {
        if (request.delta() != null && request.deltas() != null) {
            throw new InvalidCalculationException("delta and deltas cannot both be provided");
        }
        List<BigDecimal> deltas;
        if (request.delta() != null) {
            deltas = List.of(request.delta());
        } else if (request.deltas() != null && !request.deltas().isEmpty()) {
            deltas = request.deltas();
        } else {
            throw new InvalidCalculationException("delta or deltas is required");
        }
        for (BigDecimal delta : deltas) {
            if (delta == null) {
                throw new InvalidCalculationException("delta must not be null");
            }
            if (delta.signum() < 0) {
                throw new InvalidCalculationException("delta must be >= 0");
            }
        }

        CalcRequest baseRequest = new CalcRequest(
                request.price(), request.downPayment(), request.termMonths(), request.annualRate(),
                request.type(), null, request.earlyRepayments());
        LoanParams base = CalcRequestMapper.toParams(baseRequest);

        List<StressRow> result = new ArrayList<>(deltas.size());
        for (BigDecimal delta : deltas) {
            BigDecimal stressedRate = base.annualRate().add(delta);
            if (stressedRate.signum() < 0 || stressedRate.compareTo(new BigDecimal("100")) > 0) {
                throw new InvalidCalculationException("stressed annualRate must be in 0..100");
            }
            LoanParams stressed = new LoanParams(base.price(), base.downPayment(), base.termMonths(),
                    stressedRate, base.type(), base.earlyRepayments());
            CalculationResult calculation = calculator.calculate(stressed);
            result.add(new StressRow(delta,
                    calculation.summary().monthlyPayment(),
                    calculation.summary().overpayment()));
        }
        return result;
    }

    /**
     * Стресс-тест для сохранённого расчёта (совместимость со старым endpoint).
     */
    public StressRow stress(String userId, String calcId, BigDecimal delta) {
        CalculationDocument doc = getById(calcId, userId);
        LoanParams base = paramsOf(doc);
        BigDecimal stressedRate = base.annualRate().add(delta);
        if (stressedRate.signum() < 0 || stressedRate.compareTo(new BigDecimal("100")) > 0) {
            throw new InvalidCalculationException("stressed annualRate must be in 0..100");
        }
        LoanParams stressed = new LoanParams(base.price(), base.downPayment(), base.termMonths(),
                stressedRate, base.type(), base.earlyRepayments());
        CalculationResult calculation = calculator.calculate(stressed);
        return new StressRow(delta, calculation.summary().monthlyPayment(),
                calculation.summary().overpayment());
    }

    /** Восстанавливает параметры расчёта из сохранённого документа. */
    public LoanParams paramsOf(CalculationDocument doc) {
        int termMonths = doc.getTermMonths() > 0
                ? doc.getTermMonths()
                : (doc.getActualTermMonths() > 0 ? doc.getActualTermMonths() : doc.getYears() * 12);
        BigDecimal price = doc.getPrice() != null ? doc.getPrice() : doc.getAmount();
        BigDecimal downPayment = doc.getDownPayment() != null ? doc.getDownPayment() : BigDecimal.ZERO;
        return new LoanParams(price, downPayment, termMonths, doc.getAnnualRate(),
                PaymentType.valueOf(doc.getPaymentType()), List.of());
    }

    private static int yearsOf(int termMonths) {
        return (termMonths + 11) / 12;
    }
}
