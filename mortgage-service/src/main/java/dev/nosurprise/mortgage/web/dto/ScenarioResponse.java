package dev.nosurprise.mortgage.web.dto;

/**
 * Ответ сценария в контракте фронтенда (§6.2).
 */
public record ScenarioResponse(
        String id,
        String name,
        ScenarioParamsResponse params,
        ScenarioSummaryResponse summary,
        String calcId,
        String offerId,
        String createdAt,
        String updatedAt
) {}
