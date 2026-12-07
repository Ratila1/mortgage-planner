package dev.nosurprise.loan.client;

import org.springframework.web.client.RestClient;

public record KycContent(byte[] bytes, String contentType) {
}
