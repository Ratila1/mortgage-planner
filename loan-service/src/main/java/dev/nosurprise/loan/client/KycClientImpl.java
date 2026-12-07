package dev.nosurprise.loan.client;

import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import dev.nosurprise.loan.config.ServiceTokenProvider;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

public class KycClientImpl implements KycClient {

    private final RestClient rest;
    private final Duration retention;
    private final ServiceTokenProvider serviceTokenProvider;

    public KycClientImpl(RestClient.Builder builder, String baseUrl, Duration retention,
                         ServiceTokenProvider serviceTokenProvider) {
        this.rest = builder.baseUrl(baseUrl).build();
        this.retention = retention;
        this.serviceTokenProvider = serviceTokenProvider;
    }

    @Override
    public Duration retention() {
        return retention;
    }

    @Override
    public KycContent loadForAdmin(String userId, String documentId, String adminId, String ip) {
        var response = rest.get()
                .uri("/internal/v1/users/{userId}/kyc/{documentId}", userId, documentId)
                .header("X-Service-Token", serviceTokenProvider.token("loan-service"))
                .header("X-Admin-Id", adminId)
                .header("X-Admin-Ip", ip)
                .retrieve()
                .toEntity(byte[].class);
        byte[] bytes = response.getBody();
        if (bytes == null) {
            return null;
        }
        String contentType = response.getHeaders().getContentType() != null
                ? response.getHeaders().getContentType().toString()
                : "application/octet-stream";
        return new KycContent(bytes, contentType);
    }

    @Override
    public int purgeContent(List<String> documentIds) {
        if (documentIds.isEmpty()) {
            return 0;
        }
        List<UUID> uuids = documentIds.stream().map(UUID::fromString).toList();
        rest.post()
                .uri("/internal/v1/kyc/purge")
                .header("X-Service-Token", serviceTokenProvider.token("loan-service"))
                .body(new PurgeKycRequest(uuids))
                .retrieve()
                .toBodilessEntity();
        return uuids.size();
    }

    /** DTO для запроса user-service POST /internal/v1/kyc/purge. */
    public record PurgeKycRequest(List<UUID> documentIds) {
    }
}
