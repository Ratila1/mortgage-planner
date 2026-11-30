package dev.nosurprise.policy.blacklist;

import dev.nosurprise.policy.config.PolicyProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Клиент сервиса чёрного списка (BLACKLIST.md §7): POST /internal/v1/checks с ключом X-Service-Key.
 * Любой сбой (недоступен, таймаут, 401, 5xx) — исключение: скоринг без проверки ЧС не считаем (fail closed),
 * сообщение уходит на повтор, после 3 попыток — в DLQ, заявка остаётся «скоринг в процессе».
 */
@Component
public class BlacklistClient {

    static final String SERVICE_KEY_HEADER = "X-Service-Key";

    private final RestClient rest;

    public BlacklistClient(PolicyProperties properties) {
        PolicyProperties.Blacklist config = properties.blacklist();
        HttpClient http = HttpClient.newBuilder().connectTimeout(config.timeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(config.timeout());
        this.rest = RestClient.builder()
                .baseUrl(config.url())
                .requestFactory(factory)
                .defaultHeader(SERVICE_KEY_HEADER, config.serviceKey())
                .build();
    }

    /** true — человек в активном чёрном списке. */
    public boolean isBlacklisted(String phone, String lastName, String firstName, String middleName,
                                 LocalDate birthDate) {
        CheckResponse response = rest.post()
                .uri("/internal/v1/checks")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CheckRequest(phone, lastName, firstName, middleName, birthDate))
                .retrieve()
                .body(CheckResponse.class);
        if (response == null) {
            throw new IllegalStateException("blacklist-service returned an empty body");
        }
        return response.blacklisted();
    }

    record CheckRequest(String phone, String lastName, String firstName, String middleName, LocalDate birthDate) {
    }

    record CheckResponse(boolean blacklisted, List<UUID> entryIds) {
    }
}
