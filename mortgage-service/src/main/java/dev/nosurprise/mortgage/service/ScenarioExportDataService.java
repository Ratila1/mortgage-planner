package dev.nosurprise.mortgage.service;

import dev.nosurprise.mortgage.calculator.CalculationResult;
import dev.nosurprise.mortgage.calculator.EarlyRepayment;
import dev.nosurprise.mortgage.calculator.LoanParams;
import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import dev.nosurprise.mortgage.calculator.PaymentType;
import dev.nosurprise.mortgage.calculator.ScheduleRow;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.repository.OfferRepository;
import dev.nosurprise.mortgage.repository.ScenarioRepository;
import dev.nosurprise.mortgage.web.dto.EarlyRepaymentResponse;
import dev.nosurprise.mortgage.web.dto.ScenarioExportDataResponse;
import dev.nosurprise.mortgage.web.dto.ScheduleRowResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Сбор данных сценария для генерации PDF (internal для pdf-service, X-Service-Token).
 * Сценарий проверяется на принадлежность пользователю.
 */
@Service
public class ScenarioExportDataService {

    private final ScenarioRepository scenarioRepository;
    private final CalculationRepository calculationRepository;
    private final MortgageCalculator calculator;
    private final OfferRepository offerRepository;

    public ScenarioExportDataService(ScenarioRepository scenarioRepository,
                                     CalculationRepository calculationRepository,
                                     MortgageCalculator calculator,
                                     OfferRepository offerRepository) {
        this.scenarioRepository = scenarioRepository;
        this.calculationRepository = calculationRepository;
        this.calculator = calculator;
        this.offerRepository = offerRepository;
    }

    public ScenarioExportDataResponse get(String scenarioId, String userId) {
        ScenarioDocument scenario = scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + scenarioId));
        CalculationDocument calc = calculationRepository.findByCalcId(scenario.getCalcId())
                .orElseThrow(() -> new CalcNotFoundException("calculation not found: " + scenario.getCalcId()));

        BigDecimal price = scenario.getPrice() != null ? scenario.getPrice() : scenario.getAmount();
        BigDecimal downPayment = scenario.getDownPayment() != null ? scenario.getDownPayment() : BigDecimal.ZERO;
        int termMonths = scenario.getTermMonths() != null ? scenario.getTermMonths()
                : (scenario.getYears() != null ? scenario.getYears() * 12 : 0);
        BigDecimal annualRate = scenario.getAnnualRate() != null ? scenario.getAnnualRate() : calc.getAnnualRate();
        String paymentType = scenario.getPaymentType() != null ? scenario.getPaymentType() : calc.getPaymentType();
        int effectiveTermMonths = scenario.getYears() != null ? scenario.getYears() * 12 : termMonths;
        List<EarlyRepayment> earlyRepayments = scenario.getEarlyRepayments() == null
                ? List.of()
                : scenario.getEarlyRepayments();

        LoanParams params = new LoanParams(price, downPayment, effectiveTermMonths, annualRate,
                PaymentType.valueOf(paymentType), earlyRepayments);
        CalculationResult result = calculator.calculate(params);

        List<EarlyRepaymentResponse> earlyRepaymentsResponse = earlyRepayments.stream()
                .map(repayment -> new EarlyRepaymentResponse(
                        repayment.type(),
                        repayment.month(),
                        repayment.startMonth(),
                        repayment.everyMonths(),
                        repayment.untilMonth(),
                        repayment.amount() != null ? repayment.amount().toPlainString() : "0",
                        repayment.mode()))
                .toList();

        String bankName = offerBankName(scenario.getOfferId());

        return new ScenarioExportDataResponse(
                price.toPlainString(),
                downPayment.toPlainString(),
                params.loanAmount().toPlainString(),
                effectiveTermMonths,
                annualRate.toPlainString(),
                paymentType,
                earlyRepaymentsResponse,
                scenario.getCreatedAt(),
                result.summary().monthlyPayment() != null ? result.summary().monthlyPayment().toPlainString() : null,
                result.summary().overpayment() != null ? result.summary().overpayment().toPlainString() : null,
                result.summary().totalPaid() != null ? result.summary().totalPaid().toPlainString() : null,
                result.schedule().stream()
                        .map(row -> new ScheduleRowResponse(
                                row.month(),
                                row.payment() != null ? row.payment().toPlainString() : "0",
                                row.principal() != null ? row.principal().toPlainString() : "0",
                                row.interest() != null ? row.interest().toPlainString() : "0",
                                row.earlyRepayment() != null ? row.earlyRepayment().toPlainString() : "0",
                                row.balance() != null ? row.balance().toPlainString() : "0"))
                        .toList(),
                bankName,
                annualRate.toPlainString());
    }

    private String offerBankName(String offerId) {
        if (offerId == null) {
            return null;
        }
        return offerRepository.findByOfferId(offerId)
                .map(offer -> offer.getBankName())
                .orElse(null);
    }
}
