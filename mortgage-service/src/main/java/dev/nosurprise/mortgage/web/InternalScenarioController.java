package dev.nosurprise.mortgage.web;

import dev.nosurprise.mortgage.service.ScenarioExportDataService;
import dev.nosurprise.mortgage.web.dto.ScenarioExportDataResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal API mortgage-service для внутренних потребителей (pdf-service), доступ по X-Service-Token.
 * Не маршрутизируется через api-gateway.
 * Контекст /mortgage → полные пути:
 *   GET /mortgage/api/internal/scenarios/{scenarioId}?ownerId=... — данные сценария для генерации PDF
 */
@RestController
@RequestMapping("/api/internal/scenarios")
public class InternalScenarioController {

    private final ScenarioExportDataService scenarioExportDataService;

    public InternalScenarioController(ScenarioExportDataService scenarioExportDataService) {
        this.scenarioExportDataService = scenarioExportDataService;
    }

    @GetMapping("/{scenarioId}")
    public ScenarioExportDataResponse exportData(
            @RequestParam String ownerId,
            @PathVariable String scenarioId) {
        return scenarioExportDataService.get(scenarioId, ownerId);
    }
}
