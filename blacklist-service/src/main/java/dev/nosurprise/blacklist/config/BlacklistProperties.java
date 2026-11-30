package dev.nosurprise.blacklist.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки сервиса (BLACKLIST.md §6). jwtSecret — тот же JWT_SECRET, что у монолита: админка ходит сюда
 * с токеном монолита. serviceKey — общий ключ сервисов-потребителей (credit-policy) для внутреннего API;
 * пустой — внутренний API отвечает 401 на всё (безопаснее, чем открыть его без ключа).
 */
@ConfigurationProperties(prefix = "app.blacklist")
public record BlacklistProperties(String jwtSecret, String serviceKey) {

    public BlacklistProperties {
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and be at least 32 characters long");
        }
        serviceKey = serviceKey == null ? "" : serviceKey.trim();
    }
}
