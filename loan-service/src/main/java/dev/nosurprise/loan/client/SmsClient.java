package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;

public interface SmsClient {

    SmsResponse createSms(String idempotencyKey, String phone);

    VerifyResponse verify(String smsId, String code);
}
