package dev.nosurprise.policy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.time.ZoneId;

/**
 * Настройки сервиса. jwtSecret — тот же JWT_SECRET, что у монолита: админка ходит сюда с токеном монолита.
 * businessZone — пояс, в котором считается возраст на дату расчёта.
 * blacklist — сервис чёрного списка (BLACKLIST.md §7): адрес, служебный ключ, таймаут вызова.
 */
@ConfigurationProperties(prefix = "app.policy")
public record PolicyProperties(String jwtSecret, ZoneId businessZone, Blacklist blacklist) {

    public PolicyProperties {
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and be at least 32 characters long");
        }
        if (businessZone == null) {
            businessZone = ZoneId.of("Europe/Minsk");
        }
        if (blacklist == null) {
            blacklist = new Blacklist(null, null, null);
        }
    }

    public record Blacklist(String url, String serviceKey, Duration timeout) {

        public Blacklist {
            if (url == null || url.isBlank()) {
                url = "http://localhost:8093/blacklist";
            }
            // Без ключа каждый расчёт падал бы с 401 и уходил в DLQ — лучше не стартовать.
            if (serviceKey == null || serviceKey.isBlank()) {
                throw new IllegalStateException("BLACKLIST_SERVICE_KEY must be set");
            }
            if (timeout == null) {
                timeout = Duration.ofSeconds(2);
            }
        }
    }
}
