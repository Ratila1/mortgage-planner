package dev.nosurprise.auth.config;

import dev.nosurprise.auth.ratelimit.LoginLinkRateProperties;
import dev.nosurprise.auth.ratelimit.RateLimitAuthProperties;
import dev.nosurprise.auth.ratelimit.RateLimitFilter;
import dev.nosurprise.auth.ratelimit.RateLimiter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/** Registers the auth rate-limit filter after the security chain. */
@Configuration
@EnableConfigurationProperties({RateLimitAuthProperties.class, LoginLinkRateProperties.class})
public class RateLimitConfig {

    static final int ORDER_AFTER_SECURITY = -90;

    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilter(RateLimiter limiter,
                                                            RateLimitAuthProperties properties,
                                                            ObjectMapper objectMapper) {
        FilterRegistrationBean<RateLimitFilter> registration =
                new FilterRegistrationBean<>(new RateLimitFilter(limiter, properties, objectMapper));
        registration.setOrder(ORDER_AFTER_SECURITY);
        return registration;
    }
}
