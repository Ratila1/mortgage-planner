package dev.nosurprise.loan.config;

import dev.nosurprise.loan.client.CustomerClient;
import dev.nosurprise.loan.client.CustomerClientImpl;
import dev.nosurprise.loan.client.KycClient;
import dev.nosurprise.loan.client.KycClientImpl;
import dev.nosurprise.loan.client.SmsClient;
import dev.nosurprise.loan.client.SmsClientImpl;
import dev.nosurprise.loan.client.UserClient;
import dev.nosurprise.loan.client.UserClientImpl;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class ClientConfig {

    @Bean
    ServiceTokenProvider serviceTokenProvider(ClientProperties properties) {
        return new ServiceTokenProvider(properties.jwtSecret());
    }

    @Bean
    InternalServiceTokenProvider internalServiceTokenProvider(@Value("${app.service.token:}") String token) {
        return new InternalServiceTokenProvider(token);
    }

    @Bean
    CustomerClient customerClient(RestClient.Builder builder, ClientProperties properties,
                                  InternalServiceTokenProvider tokenProvider) {
        return new CustomerClientImpl(builder, properties.user(), tokenProvider);
    }

    @Bean
    KycClient kycClient(RestClient.Builder builder, ClientProperties properties,
                        InternalServiceTokenProvider tokenProvider) {
        return new KycClientImpl(builder, properties.user(), properties.kycRetention(), tokenProvider);
    }

    @Bean
    SmsClient smsClient(RestClient.Builder builder, ClientProperties properties,
                        ServiceTokenProvider tokenProvider) {
        return new SmsClientImpl(builder, properties.sms(), tokenProvider);
    }

    @Bean
    UserClient userClient(RestClient.Builder builder, ClientProperties properties,
                          InternalServiceTokenProvider tokenProvider) {
        return new UserClientImpl(builder, properties.user(), tokenProvider);
    }

    @ConfigurationProperties(prefix = "app.clients")
    public record ClientProperties(String customer, String kyc, String sms, String user,
                                   java.time.Duration kycRetention, String jwtSecret) {

        public ClientProperties {
            if (customer == null) customer = "http://user-service:8095";
            if (kyc == null) kyc = "http://user-service:8095";
            if (sms == null) sms = "http://sms-verification-service:8091";
            if (user == null) user = "http://user-service:8095";
            if (kycRetention == null) kycRetention = java.time.Duration.ofDays(7);
            if (jwtSecret == null) jwtSecret = "";
        }
    }
}
