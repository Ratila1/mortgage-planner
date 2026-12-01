package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;
import dev.nosurprise.loan.config.ServiceTokenProvider;

import java.util.Map;

public class SmsClientImpl implements SmsClient {

    private final RestClient rest;
    private final ServiceTokenProvider serviceTokenProvider;

    public SmsClientImpl(RestClient.Builder builder, String baseUrl, ServiceTokenProvider serviceTokenProvider) {
        this.rest = builder.baseUrl(baseUrl).build();
        this.serviceTokenProvider = serviceTokenProvider;
    }

    @Override
    public SmsResponse createSms(String idempotencyKey, String phone) {
        return rest.post()
                .uri("/api/v1/sms")
                .header("Idempotency-Key", idempotencyKey)
                .header("Authorization", "Bearer " + serviceTokenProvider.token("sms-client"))
                .body(Map.of("phone", phone))
                .retrieve()
                .body(SmsResponse.class);
    }

    @Override
    public VerifyResponse verify(String smsId, String code) {
        return rest.post()
                .uri("/api/v1/sms/{smsId}/verify", smsId)
                .header("Authorization", "Bearer " + serviceTokenProvider.token("sms-client"))
                .body(Map.of("code", code))
                .retrieve()
                .body(VerifyResponse.class);
    }
}



