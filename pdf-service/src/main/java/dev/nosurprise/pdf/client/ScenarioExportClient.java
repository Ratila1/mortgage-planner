package dev.nosurprise.pdf.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Клиент mortgage-service для получения данных сценария для генерации PDF
 * (internal эндпоинт: GET /mortgage/api/internal/scenarios/{scenarioId}?ownerId=...,
 * сервисный токен X-Service-Token).
 */
@Component
public class ScenarioExportClient {

    private final RestClient restClient;

    public ScenarioExportClient(@Value("${app.pdf.mortgage.base-url:http://mortgage-service:8095}") String mortgageBaseUrl,
                                 @Value("${app.pdf.service-token:}") String serviceToken) {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(30).toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(mortgageBaseUrl)
                .defaultHeader("X-Service-Token", serviceToken)
                .requestFactory(factory)
                .build();
    }

    public ScenarioExportData fetchExportData(java.util.UUID scenarioId, java.util.UUID ownerId) {
        ResponseEntity<ScenarioExportData> response = restClient.get()
                .uri("/mortgage/api/internal/scenarios/{scenarioId}?ownerId={ownerId}", scenarioId, ownerId)
                .retrieve()
                .toEntity(ScenarioExportData.class);
        ScenarioExportData data = response.getBody();
        if (data == null) {
            throw new IllegalStateException("empty export data for scenario " + scenarioId);
        }
        return data;
    }
}
