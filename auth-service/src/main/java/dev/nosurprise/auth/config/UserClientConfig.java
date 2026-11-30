package dev.nosurprise.auth.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.netty.channel.ChannelOption;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

@Configuration
@EnableConfigurationProperties(UserClientProperties.class)
public class UserClientConfig {

    public static final String SERVICE_TOKEN_HEADER = "X-Service-Token";
    public static final String CALLER_SERVICE_HEADER = "X-Caller-Service";
    public static final String CALLER_SERVICE = "auth";

    @Bean
    public WebClient userWebClient(UserClientProperties properties) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) properties.connectTimeout().toMillis())
                .responseTimeout(properties.responseTimeout());
        return WebClient.builder()
                .baseUrl(properties.baseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .defaultHeader(SERVICE_TOKEN_HEADER, properties.serviceToken())
                .defaultHeader(CALLER_SERVICE_HEADER, CALLER_SERVICE)
                .build();
    }

    @Bean
    public CircuitBreaker userClientCircuitBreaker(UserClientProperties properties) {
        UserClientProperties.CircuitBreakerSettings settings = properties.circuitBreaker();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(settings.failureRateThreshold())
                .slidingWindowSize(settings.slidingWindowSize())
                // Without an explicit minimum the COUNT_BASED breaker waits for 100 calls and never opens.
                .minimumNumberOfCalls(Math.max(5, settings.slidingWindowSize() / 2))
                .waitDurationInOpenState(settings.waitDurationInOpenState())
                .permittedNumberOfCallsInHalfOpenState(settings.permittedNumberOfCallsInHalfOpenState())
                // A 4xx is an answer of the service (wrong credentials, unknown user), not its failure.
                .ignoreException(throwable -> throwable
                        instanceof org.springframework.web.reactive.function.client.WebClientResponseException response
                        && response.getStatusCode().is4xxClientError())
                .build();
        return CircuitBreakerRegistry.of(config).circuitBreaker("user-client");
    }
}
