package dev.nosurprise.notification.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Проверка обязательной конфигурации при старте.
 * Сервис не должен стартовать с пустым service-token — иначе внутренние
 * эндпоинты /api/internal/** недоступны.
 */
@Configuration
public class StartupConfig {

    @Bean
    ApplicationRunner validateServiceToken(@Value("${app.notification.service-token:}") String serviceToken) {
        return args -> {
            if (serviceToken == null || serviceToken.isBlank()) {
                throw new IllegalStateException(
                        "app.notification.service-token must be configured (internal endpoints require it)");
            }
        };
    }
}
