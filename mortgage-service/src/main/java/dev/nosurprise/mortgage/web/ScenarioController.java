package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.calculator.EarlyRepayment;
import dev.nosurprise.mortgage.domain.ScenarioDocument;
import dev.nosurprise.mortgage.service.PdfNotFoundException;
import dev.nosurprise.mortgage.service.PdfNotReadyException;
import dev.nosurprise.mortgage.service.ScenarioNotFoundException;
import dev.nosurprise.mortgage.service.ScenarioService;
import dev.nosurprise.mortgage.web.dto.CreateScenarioFromParamsRequest;
import dev.nosurprise.mortgage.web.dto.CreateScenarioRequest;
import dev.nosurprise.mortgage.web.dto.EarlyRepaymentResponse;
import dev.nosurprise.mortgage.web.dto.ScenarioParamsResponse;
import dev.nosurprise.mortgage.web.dto.ScenarioResponse;
import dev.nosurprise.mortgage.web.dto.ScenarioSummaryResponse;
import dev.nosurprise.mortgage.web.dto.UpdateScenarioRequest;
import jakarta.validation.Valid;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * REST API сценариев ипотеки (§6.2).
 * Контекст /mortgage → полные пути:
 *   POST /mortgage/api/scenarios — создать сценарий из параметров
 *   POST /mortgage/api/scenarios/{calcId} — создать сценарий для расчёта
 *   GET /mortgage/api/scenarios — список сценариев пользователя
 *   GET /mortgage/api/scenarios/{scenarioId} — получить сценарий
 *   PUT /mortgage/api/scenarios/{scenarioId} — обновить сценарий
 *   DELETE /mortgage/api/scenarios/{scenarioId} — удалить сценарий
 *   GET /mortgage/api/scenarios/compare?ids=... — сравнение сценариев
 */
@RestController
@RequestMapping("/api/scenarios")
public class ScenarioController {

    private final ScenarioService scenarioService;
    private final dev.nosurprise.mortgage.client.PdfServiceClient pdfServiceClient;

    public ScenarioController(ScenarioService scenarioService,
                              dev.nosurprise.mortgage.client.PdfServiceClient pdfServiceClient) {
        this.scenarioService = scenarioService;
        this.pdfServiceClient = pdfServiceClient;
    }

    @PostMapping
    public ResponseEntity<ScenarioResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateScenarioFromParamsRequest request) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioService.createFromParams(
                userId, request.name(), request.params(), request.offerId());
        return ResponseEntity.ok(toResponse(doc));
    }

    @PostMapping("/{calcId}")
    public ResponseEntity<ScenarioResponse> createForCalc(
            @PathVariable String calcId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateScenarioRequest request) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioService.create(userId, calcId, request);
        return ResponseEntity.ok(toResponse(doc));
    }

    @GetMapping
    public List<ScenarioResponse> list(@AuthenticationPrincipal Jwt jwt) {
        String userId = jwt.getSubject();
        return scenarioService.listByUser(userId).stream().map(this::toResponse).toList();
    }

    @GetMapping("/{scenarioId}")
    public ResponseEntity<ScenarioResponse> get(
            @PathVariable String scenarioId,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioService.getByIdAndUser(scenarioId, userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + scenarioId));
        return ResponseEntity.ok(toResponse(doc));
    }

    @PutMapping("/{scenarioId}")
    public ResponseEntity<ScenarioResponse> update(
            @PathVariable String scenarioId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateScenarioRequest request) {
        String userId = jwt.getSubject();
        ScenarioDocument doc = scenarioService.update(userId, scenarioId, request);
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

    /**
     * Запускает асинхронную генерацию PDF для сценария (export.pdf.requested → pdf-service).
     * Возвращает 202: готовность узнаёт через уведомление PDF_READY.
     */
    @PostMapping("/{id}/export/pdf")
    public ResponseEntity<Void> exportPdf(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        String userId = jwt.getSubject();
        scenarioService.requestExport(userId, id.toString());
        return ResponseEntity.accepted().build();
    }

    /**
     * Скачивает сформированный PDF сценария (прокси через pdf-service, X-Service-Token).
     * PDF не готов → 409 PDF_NOT_READY; нет документа → 404 PDF_NOT_FOUND.
     */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<Resource> downloadPdf(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        String userId = jwt.getSubject();
        scenarioService.getByIdAndUser(id.toString(), userId)
                .orElseThrow(() -> new ScenarioNotFoundException("scenario not found: " + id));

        String pdfId = pdfServiceClient.findPdfId(userId, id.toString());
        if (pdfId == null) {
            throw new PdfNotReadyException("pdf not ready for scenario: " + id);
        }
        byte[] bytes = pdfServiceClient.downloadPdf(pdfId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"scenario-" + id + ".pdf\"")
                .body(new ByteArrayResource(bytes));
    }

    @GetMapping("/compare")
    public List<ScenarioResponse> compare(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("ids") List<String> ids) {
        String userId = jwt.getSubject();
        return scenarioService.compare(userId, ids).stream()
                .map(this::toResponse)
                .toList();
    }

    private ScenarioResponse toResponse(ScenarioDocument doc) {
        int termMonths = doc.getTermMonths() != null ? doc.getTermMonths()
                : (doc.getYears() != null ? doc.getYears() * 12 : 0);
        List<EarlyRepaymentResponse> earlyRepayments = doc.getEarlyRepayments() == null ? List.of()
                : doc.getEarlyRepayments().stream().map(ScenarioController::toEarlyRepayment).toList();

        ScenarioParamsResponse params = new ScenarioParamsResponse(
                money(doc.getPrice() != null ? doc.getPrice() : doc.getAmount()),
                money(doc.getDownPayment()),
                termMonths,
                money(doc.getAnnualRate()),
                doc.getPaymentType(),
                earlyRepayments);

        int actualTermMonths = doc.getActualTermMonths() != null ? doc.getActualTermMonths() : termMonths;
        ScenarioSummaryResponse summary = new ScenarioSummaryResponse(
                money(doc.getMonthlyPayment()),
                money(doc.getTotalInterest()),
                money(doc.getTotalPayment()),
                actualTermMonths);

        return new ScenarioResponse(
                doc.getScenarioId(),
                doc.getName(),
                params,
                summary,
                doc.getCalcId(),
                doc.getOfferId(),
                doc.getCreatedAt() != null ? doc.getCreatedAt().toString() : null,
                doc.getUpdatedAt() != null ? doc.getUpdatedAt().toString() : null);
    }

    private static EarlyRepaymentResponse toEarlyRepayment(EarlyRepayment repayment) {
        return new EarlyRepaymentResponse(
                repayment.type(),
                repayment.month(),
                repayment.startMonth(),
                repayment.everyMonths(),
                repayment.untilMonth(),
                money(repayment.amount()),
                repayment.mode());
    }

    private static String money(BigDecimal value) {
        return value == null ? "0.00" : value.toPlainString();
    }
}
