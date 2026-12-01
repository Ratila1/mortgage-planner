package dev.nosurprise.loan.config;

import dev.nosurprise.loan.LoanProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LoanProperties.class)
public class LoanConfig {
}
