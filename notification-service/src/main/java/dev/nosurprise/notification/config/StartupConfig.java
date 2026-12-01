package dev.nosurprise.notification.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Проверка обязательной конфигурации при старте.
 * Сервис не должен стартовать с пустым service-token — иначе внутренние
 * эндпоинты /api/internal/** недоступны.
 * Тестовый JWT-декодер не должен случайно оказаться активным без JWKS.
 */
@Configuration
public class StartupConfig {

    private static final Logger log = LoggerFactory.getLogger(StartupConfig.class);

    @Bean
    ApplicationRunner validateServiceToken(@Value("${app.notification.service-token:}") String serviceToken) {
        return args -> {
            if (serviceToken == null || serviceToken.isBlank()) {
                throw new IllegalStateException(
                        "app.notification.service-token must be configured (internal endpoints require it)");
            }
        };
    }

    @Bean
    ApplicationRunner warnTestTokenWithoutJwks(@Value("${app.notification.service-token:}") String serviceToken,
                                               @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri:}") String jwkSetUri,
                                               @Value("${app.test-token:}") String testToken) {
        return args -> {
            if (testToken != null && !testToken.isBlank() && (jwkSetUri == null || jwkSetUri.isBlank())) {
                log.warn("app.test-token is configured without jwk-set-uri: test JWT decoder is active. "
                        + "Do not use this combination in production.");
            }
        };
    }
}
