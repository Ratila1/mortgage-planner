package dev.nosurprise.loan.config;

import dev.nosurprise.loan.LoanProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LoanProperties.class)
@EnableJpaRepositories(basePackages = "dev.nosurprise.common.outbox")
public class LoanConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
