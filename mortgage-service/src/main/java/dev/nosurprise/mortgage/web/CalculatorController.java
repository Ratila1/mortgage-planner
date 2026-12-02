package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.calculator.StressRow;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.domain.ScheduleRowDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.service.CalculationService;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.CalcResponse;
import dev.nosurprise.mortgage.web.dto.SavingsResponse;
import dev.nosurprise.mortgage.web.dto.ScheduleRowResponse;
import dev.nosurprise.mortgage.web.dto.StressRequest;
import dev.nosurprise.mortgage.web.dto.StressResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * REST API расчётов ипотеки (§5).
 * Контекст /mortgage → полные пути:
 *   POST /mortgage/api/calc — создать расчёт (публично)
 *   GET  /mortgage/api/calc/{calcId} — получить расчёт (публично)
 *   POST /mortgage/api/calc/stress — стресс-тест (публично)
 *   GET  /mortgage/api/calc — список расчётов пользователя
 */
@RestController
@RequestMapping("/api/calc")
public class CalculatorController {

    private final CalculationService calculationService;
    private final CalculationRepository calculationRepository;

    public CalculatorController(CalculationService calculationService, CalculationRepository calculationRepository) {
        this.calculationService = calculationService;
        this.calculationRepository = calculationRepository;
    }

    @PostMapping
    public CalcResponse calculate(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CalcRequest request) {
        return toResponse(calculationService.create(userId(jwt), request));
    }

    @GetMapping("/{calcId}")
    public CalcResponse getCalculation(
            @PathVariable String calcId,
            @AuthenticationPrincipal Jwt jwt) {
        return toResponse(calculationService.getById(calcId, userId(jwt)));
    }

    @PostMapping("/stress")
    public List<StressResponse> stress(@Valid @RequestBody StressRequest request) {
        return calculationService.stress(request).stream()
                .map(CalculatorController::toStressResponse)
                .toList();
    }

    /** Старый endpoint стресс-теста по сохранённому расчёту. */
    @PostMapping("/{calcId}/stress")
    public StressResponse stressForCalc(
            @PathVariable String calcId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody Map<String, BigDecimal> body) {
        BigDecimal delta = body.getOrDefault("rateDelta", body.get("delta"));
        if (delta == null) {
            throw new dev.nosurprise.mortgage.calculator.InvalidCalculationException("rateDelta is required");
        }
        return toStressResponse(calculationService.stress(userId(jwt), calcId, delta));
    }

    @GetMapping
    public Page<CalcResponse> listCalculations(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20) Pageable pageable) {
        String userId = userId(jwt);
        if (userId == null) {
            return Page.empty(pageable);
        }
        return calculationRepository.findByUserId(userId, pageable).map(this::toResponse);
    }

    private static String userId(Jwt jwt) {
        return jwt == null ? null : jwt.getSubject();
    }

    private CalcResponse toResponse(CalculationDocument doc) {
        List<ScheduleRowResponse> schedule = doc.getSchedule() == null ? List.of()
                : doc.getSchedule().stream()
                        .map(CalculatorController::toScheduleRow)
                        .toList();

        SavingsResponse savings = doc.getSavingsOverpaymentSaved() == null ? null
                : new SavingsResponse(doc.getSavingsOverpaymentSaved().toPlainString(),
                        doc.getSavingsMonthsSaved() == null ? 0 : doc.getSavingsMonthsSaved());

        int termMonths = doc.getActualTermMonths() > 0 ? doc.getActualTermMonths() : schedule.size();
        return new CalcResponse(
                doc.getCalcId(),
                money(doc.getAmount()),
                money(doc.getMonthlyPayment()),
                money(doc.getTotalInterest()),
                money(doc.getTotalPayment()),
                termMonths,
                savings,
                schedule);
    }

    private static ScheduleRowResponse toScheduleRow(ScheduleRowDocument r) {
        return new ScheduleRowResponse(
                r.getMonth(),
                money(r.getPayment()),
                money(r.getPrincipal()),
                money(r.getInterest()),
                money(r.getEarlyRepayment()),
                money(r.getRemainingBalance()));
    }

    private static StressResponse toStressResponse(StressRow row) {
        return new StressResponse(row.delta(), row.monthlyPayment().toPlainString(),
                row.overpayment().toPlainString());
    }

    private static String money(BigDecimal value) {
        return value == null ? "0.00" : value.toPlainString();
    }
}
