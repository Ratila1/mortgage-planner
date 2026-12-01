package dev.nosurprise.auth.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Per-email limit of magic-link requests: 3 requests per 10 minutes. */
@ConfigurationProperties(prefix = "app.ratelimit.login-link")
public record LoginLinkRateProperties(int perEmail, Duration window) {

    public LoginLinkRateProperties {
        if (perEmail <= 0) {
            perEmail = 3;
        }
        if (window == null) {
            window = Duration.ofMinutes(10);
        }
    }
}
