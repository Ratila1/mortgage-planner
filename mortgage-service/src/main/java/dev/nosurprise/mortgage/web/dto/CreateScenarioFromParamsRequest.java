package dev.nosurprise.mortgage.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * POST /api/scenarios: {name, params, offerId?} — считает и сохраняет сценарий.
 */
public record CreateScenarioFromParamsRequest(
        @NotBlank String name,
        @NotNull @Valid CalcRequest params,
        String offerId
) {}
