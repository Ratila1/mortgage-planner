package dev.nosurprise.mortgage.client;

import dev.nosurprise.mortgage.service.PdfNotFoundException;
import dev.nosurprise.mortgage.service.PdfNotReadyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.List;

/**
 * Клиент pdf-service для чтения сформированных PDF (service-to-service, X-Service-Token).
 * Внутренние эндпоинты pdf-service:
 *   GET /pdf/api/internal/documents/scenario/{scenarioId}?ownerId=... — id PDF для сценария;
 *   GET /pdf/api/internal/documents/{pdfId} — байты PDF.
 */
@Component
public class PdfServiceClient {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PdfServiceClient.class);

    private final RestClient restClient;

    @Autowired
    public PdfServiceClient(@Value("${app.mortgage.pdf.uri:http://pdf-service:8094/pdf}") String pdfUri,
                             @Value("${app.mortgage.service-token:}") String serviceToken) {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(30).toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(pdfUri)
                .defaultHeader("X-Service-Token", serviceToken)
                .requestFactory(factory)
                .build();
    }

    PdfServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * Возвращает id последнего PDF для сценария или {@code null}, если документ ещё не готов.
     */
    public String findPdfId(String ownerId, String scenarioId) {
        try {
            ResponseEntity<List<String>> response = restClient.get()
                    .uri("/api/internal/documents/scenario/{scenarioId}?ownerId={ownerId}", scenarioId, ownerId)
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {});
            List<String> ids = response.getBody();
            if (ids == null || ids.isEmpty()) {
                return null;
            }
            return ids.get(0);
        } catch (Exception ex) {
            log.warn("pdf-service call failed for scenario {}: {}", scenarioId, ex.getMessage());
            throw new PdfNotReadyException("pdf not ready for scenario: " + scenarioId);
        }
    }

    /**
     * Скачивает байты PDF по id документа.
     */
    public byte[] downloadPdf(String pdfId) {
        try {
            ResponseEntity<byte[]> response = restClient.get()
                    .uri("/api/internal/documents/{pdfId}", pdfId)
                    .retrieve()
                    .toEntity(byte[].class);
            byte[] body = response.getBody();
            if (body == null || body.length == 0) {
                throw new PdfNotFoundException("pdf not found for id: " + pdfId);
            }
            return body;
        } catch (PdfNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("pdf-service download failed for pdf {}: {}", pdfId, ex.getMessage());
            throw new PdfNotFoundException("pdf not found for id: " + pdfId);
        }
    }
}
