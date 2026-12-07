package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;

public interface UserClient {

    void assertNotBlocked(String userId);
}
