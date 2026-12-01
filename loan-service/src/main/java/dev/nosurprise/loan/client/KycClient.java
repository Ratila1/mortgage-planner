package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

public interface KycClient {

    KycContent loadForAdmin(String userId, String documentId, String adminId, String ip);

    int purgeContent(List<String> documentIds);

    Duration retention();
}
