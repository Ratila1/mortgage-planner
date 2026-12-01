package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;

public interface CustomerClient {

    CustomerProfile getProfile(String userId);

    CustomerProfile saveProfile(String userId, CustomerProfile profile);

    boolean isPhoneVerified(String userId);

    String getKycDocumentId(String userId);
}
