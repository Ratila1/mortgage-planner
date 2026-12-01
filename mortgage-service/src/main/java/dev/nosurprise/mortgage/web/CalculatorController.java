package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.calculator.StressResult;
import dev.nosurprise.mortgage.domain.CalculationDocument;
import dev.nosurprise.mortgage.repository.CalculationRepository;
import dev.nosurprise.mortgage.service.CalculationService;
import dev.nosurprise.mortgage.web.dto.CalcRequest;
import dev.nosurprise.mortgage.web.dto.CalcResponse;
import dev.nosurprise.mortgage.web.dto.StressRequest;
import dev.nosurprise.mortgage.web.dto.StressResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API расчётов ипотеки (§Этап C).
 * Контекст /mortgage → полные пути:
 *   POST /mortgage/api/calc — создать расчёт
 *   GET /mortgage/api/calc/{calcId} — получить расчёт
 *   POST /mortgage/api/calc/{calcId}/stress — стресс-тест
 *   GET /mortgage/api/calc — список расчётов пользователя
 */
@RestController
@RequestMapping("/api/calc")
public class CalculatorController {

    private static final Logger log = LoggerFactory.getLogger(CalculatorController.class);

    private final CalculationService calculationService;
    private final CalculationRepository calculationRepository;

    public CalculatorController(CalculationService calculationService, CalculationRepository calculationRepository) {
        this.calculationService = calculationService;
        this.calculationRepository = calculationRepository;
    }

    @PostMapping
    public ResponseEntity<CalcResponse> calculate(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CalcRequest request) {
        log.debug("Received calc request: {}", request);
        String userId = jwt.getSubject();
        CalculationDocument doc = calculationService.create(userId, request);
        return ResponseEntity.ok(toResponse(doc));
    }

    @GetMapping("/{calcId}")
    public ResponseEntity<CalcResponse> getCalculation(
            @PathVariable String calcId,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = jwt.getSubject();
        CalculationDocument doc = calculationService.getById(calcId, userId);
        return ResponseEntity.ok(toResponse(doc));
    }

    @PostMapping("/{calcId}/stress")
    public ResponseEntity<StressResponse> stressForCalc(
            @PathVariable String calcId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StressRequest request) {
        String userId = jwt.getSubject();
        dev.nosurprise.mortgage.calculator.StressResult result = calculationService.stress(userId, calcId, request);
        return ResponseEntity.ok(new StressResponse(
                result.baseMonthlyPayment(), result.stressedMonthlyPayment(),
                result.baseTotalInterest(), result.stressedTotalInterest(),
                result.baseTotalPayment(), result.stressedTotalPayment(),
                result.rateDelta()
        ));
    }

    @GetMapping
    public org.springframework.data.domain.Page<CalcResponse> listCalculations(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20) Pageable pageable) {
        String userId = jwt.getSubject();
        return calculationRepository.findByUserId(userId, pageable)
                .map(this::toResponse);
    }

    private CalcResponse toResponse(CalculationDocument doc) {
        List<dev.nosurprise.mortgage.web.dto.ScheduleRowResponse> schedule = doc.getSchedule().stream()
                .map(r -> new dev.nosurprise.mortgage.web.dto.ScheduleRowResponse(
                        r.getMonth(), r.getPayment(), r.getPrincipal(), r.getInterest(),
                        r.getEarlyRepayment(), r.getRemainingBalance()))
                .toList();

        return new CalcResponse(
                doc.getCalcId(),
                doc.getMonthlyPayment(), doc.getTotalPayment(), doc.getTotalInterest(),
                doc.getTotalPrincipal(), doc.getTotalEarlyRepayment(),
                schedule,
                new dev.nosurprise.mortgage.web.dto.LoanSummaryResponse(
                        doc.getAmount(), doc.getAnnualRate(), doc.getYears(), doc.getPaymentType()
                )
        );
    }
}