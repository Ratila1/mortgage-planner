package dev.nosurprise.auth.config;

import dev.nosurprise.auth.service.JwtProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the JWT settings (key directory/PEM files, issuer, audience, TTLs). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {
}
