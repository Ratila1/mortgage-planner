package dev.nosurprise.loan.client;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import dev.nosurprise.loan.config.InternalServiceTokenProvider;

import java.math.BigDecimal;

public class CustomerClientImpl implements CustomerClient {

    private final RestClient rest;
    private final InternalServiceTokenProvider serviceTokenProvider;

    public CustomerClientImpl(RestClient.Builder builder, String baseUrl,
                              InternalServiceTokenProvider serviceTokenProvider) {
        this.rest = builder.baseUrl(baseUrl).build();
        this.serviceTokenProvider = serviceTokenProvider;
    }

    @Override
    public CustomerProfile getProfile(String userId) {
        ProfileDto dto = rest.get()
                .uri("/internal/v1/users/{id}/profile", userId)
                .header("X-Service-Token", serviceTokenProvider.token())
                .retrieve()
                .body(ProfileDto.class);
        if (dto == null) {
            return null;
        }
        return new CustomerProfile(
                dto.lastName(), dto.firstName(), dto.middleName(), dto.phone(),
                dto.monthlyIncome() == null ? null : new BigDecimal(dto.monthlyIncome()),
                dto.birthDate(), dto.sex(), dto.country(), dto.city(), dto.phoneVerified());
    }

    @Override
    public CustomerProfile saveProfile(String userId, CustomerProfile profile) {
        ProfileDataDto request = new ProfileDataDto(
                profile.lastName(), profile.firstName(), profile.middleName(), profile.phone(),
                profile.monthlyIncome(), profile.birthDate(),
                profile.sex() == null ? null : profile.sex(),
                profile.country(), profile.city());
        ProfileDto dto = rest.put()
                .uri("/internal/v1/users/{id}/profile", userId)
                .header("X-Service-Token", serviceTokenProvider.token())
                .body(request)
                .retrieve()
                .body(ProfileDto.class);
        if (dto == null) {
            return null;
        }
        return new CustomerProfile(
                dto.lastName(), dto.firstName(), dto.middleName(), dto.phone(),
                dto.monthlyIncome() == null ? null : new BigDecimal(dto.monthlyIncome()),
                dto.birthDate(), dto.sex(), dto.country(), dto.city(), dto.phoneVerified());
    }

    @Override
    public boolean isPhoneVerified(String userId) {
        try {
            rest.get()
                    .uri("/internal/v1/users/{id}/profile", userId)
                    .header("X-Service-Token", serviceTokenProvider.token())
                    .retrieve()
                    .body(ProfileDto.class);
            return true;
        } catch (HttpClientErrorException.NotFound ex) {
            return false;
        }
    }

    @Override
    public String getKycDocumentId(String userId) {
        KycDto dto = rest.get()
                .uri("/internal/v1/users/{id}/kyc/latest", userId)
                .header("X-Service-Token", serviceTokenProvider.token())
                .retrieve()
                .body(KycDto.class);
        if (dto == null || !dto.contentAvailable()) {
            return null;
        }
        return dto.id().toString();
    }

    /** DTO для ответа user-service GET /internal/v1/users/{id}/profile. */
    public record ProfileDto(String lastName, String firstName, String middleName, String phone,
                             boolean phoneVerified, String monthlyIncome, java.time.LocalDate birthDate,
                             String sex, String country, String city, Long version) {
    }

    /** DTO для запроса user-service PUT /internal/v1/users/{id}/profile. */
    public record ProfileDataDto(String lastName, String firstName, String middleName, String phone,
                                 BigDecimal monthlyIncome, java.time.LocalDate birthDate,
                                 String sex, String country, String city) {
    }

    /** DTO для ответа user-service GET /internal/v1/users/{id}/kyc/latest. */
    public record KycDto(java.util.UUID id, String contentType, int sizeBytes, String sha256,
                         java.time.Instant uploadedAt, boolean contentAvailable) {
    }
}
