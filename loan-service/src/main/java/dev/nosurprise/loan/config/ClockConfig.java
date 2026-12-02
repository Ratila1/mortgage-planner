package dev.nosurprise.loan.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Единственный источник «сейчас» для задач, сроков и скоринга (как в остальных сервисах).
 * В монолите этот бин давал dev.nosurprise.common.ClockConfig; при выносе модуля он не переехал.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
