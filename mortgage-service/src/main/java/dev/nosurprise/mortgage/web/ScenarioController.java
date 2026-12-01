package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.service.ScenarioNotFoundException;
import dev.nosurprise.mortgage.service.ScenarioService;
import dev.nosurprise.mortgage.web.dto.CreateScenarioRequest;
import dev.nosurprise.mortgage.web.dto.ScenarioResponse;
import dev.nosurprise.mortgage.web.dto.UpdateScenarioRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API сценариев ипотеки (§Этап C).
 * Контекст /mortgage → полные пути:
 *   POST /mortgage/api/scenarios/{calcId} — создать сценарий для расчёта
 *   GET /mortgage/api/scenarios — список сценариев пользователя
 *   GET /mortgage/api/scenarios/{scenarioId} — получить сценарий
 *   PUT /mortgage/api/scenarios/{scenarioId} — обновить сценарий
 *   DELETE /mortgage/api/scenarios/{scenarioId} — удалить сценарий
 *   GET /mortgage/api/scenarios/compare — сравнение сценариев
 */
@RestController
@RequestMapping("/api/scenarios")
public class ScenarioController {

    private final ScenarioService scenarioService;
    private final dev.nosurprise.mortgage.repository.ScenarioRepository scenarioRepository;

    public ScenarioController(ScenarioService scenarioService,
                              dev.nosurprise.mortgage.repository.ScenarioRepository scenarioRepository) {
        this.scenarioService = scenarioService;
        this.scenarioRepository = scenarioRepository;
    }

    @PostMapping("/{calcId}")
    public ResponseEntity<ScenarioResponse> createForCalc(
            @PathVariable String calcId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CreateScenarioRequest request) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioService.create(userId, calcId, request);
        return ResponseEntity.ok(toResponse(doc));
    }

    @GetMapping
    public Page<ScenarioResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20) Pageable pageable) {
        String userId = jwt.getSubject();
        List<ScenarioDocument> scenarios = scenarioRepository.findByUserId(userId);
        return new PageImpl<>(scenarios.stream().map(this::toResponse).toList(), pageable, scenarios.size());
    }

    @GetMapping("/{scenarioId}")
    public ResponseEntity<ScenarioResponse> get(
            @PathVariable String scenarioId,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioRepository.findByScenarioIdAndUserId(scenarioId, userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + scenarioId));
        return ResponseEntity.ok(toResponse(doc));
    }

    @PutMapping("/{scenarioId}")
    public ResponseEntity<ScenarioResponse> update(
            @PathVariable String scenarioId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody UpdateScenarioRequest request) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioService.update(jwt.getSubject(), scenarioId, request);
        return ResponseEntity.ok(toResponse(doc));
    }

    @DeleteMapping("/{scenarioId}")
    public ResponseEntity<Void> delete(
            @PathVariable String scenarioId,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = jwt.getSubject();
        scenarioService.delete(userId, scenarioId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/compare")
    public List<ScenarioResponse> compare(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam List<String> scenarioIds) {
        String userId = jwt.getSubject();
        return scenarioService.compare(userId, scenarioIds).stream()
                .map(this::toResponse)
                .toList();
    }

    private ScenarioResponse toResponse(ScenarioDocument doc) {
        return new ScenarioResponse(
                doc.getScenarioId(), doc.getCalcId(), doc.getName(), doc.getDescription(),
                doc.getAmount(), doc.getAnnualRate(), doc.getYears(), doc.getPaymentType(),
                doc.getMonthlyPayment(), doc.getTotalPayment(), doc.getTotalInterest(), doc.getTotalOverpayment()
        );
    }
}