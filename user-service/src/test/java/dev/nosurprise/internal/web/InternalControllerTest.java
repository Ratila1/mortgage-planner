package dev.nosurprise.internal.web;

import dev.nosurprise.config.SecurityConfig;
import dev.nosurprise.identity.Provider;
import dev.nosurprise.identity.Role;
import dev.nosurprise.identity.UserEntity;
import dev.nosurprise.identity.UserService;
import dev.nosurprise.kyc.KycMetadata;
import dev.nosurprise.kyc.KycService;
import dev.nosurprise.profile.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * /internal/v1/** is a service-to-service API: X-Service-Token is required, and the payload never
 * contains password material even though the raw password crosses this boundary on input.
 */
@WebMvcTest(controllers = InternalController.class, properties = {
        "app.service.token=test-service-token",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:1/.well-known/jwks.json",
        "app.jwt.issuer=nosurprise-auth",
        "app.jwt.audience=nosurprise-api"
})
@Import(SecurityConfig.class)
class InternalControllerTest {

    private static final String SERVICE_TOKEN = "test-service-token";
    private static final UUID USER_ID = UUID.fromString("5f1b1c1e-6a0f-4d1d-9a5c-2f7a1a0b9c11");
    private static final UUID KYC_ID = UUID.fromString("9a0e4a3c-2b1f-4f27-8b5d-0c1e2f3a4b5c");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ProfileService profileService;

    @MockitoBean
    private KycService kycService;

    @Test
    void missingServiceTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/internal/v1/users/{id}", USER_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(userService, profileService, kycService);
    }

    @Test
    void wrongServiceTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/internal/v1/users/{id}", USER_ID)
                        .header("X-Service-Token", "another-service-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(userService, profileService, kycService);
    }

    @Test
    void identityIsReturnedWithoutPasswordMaterial() throws Exception {
        given(userService.findById(USER_ID)).willReturn(Optional.of(user()));

        mockMvc.perform(get("/internal/v1/users/{id}", USER_ID).header("X-Service-Token", SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.provider").value("LOCAL"))
                .andExpect(jsonPath("$.blocked").value(false))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void credentialVerificationReturnsIdentityWithoutPasswordMaterial() throws Exception {
        given(userService.verifyCredentials("user@example.com", "password123")).willReturn(user());

        mockMvc.perform(post("/internal/v1/credentials/verify")
                        .header("X-Service-Token", SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void localUserCreationReportsWhetherTheAccountWasCreated() throws Exception {
        given(userService.createLocalUser("new@example.com", "password123"))
                .willReturn(new UserService.LocalUser(user(), true));

        mockMvc.perform(post("/internal/v1/users/local")
                        .header("X-Service-Token", SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"new@example.com","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(true))
                .andExpect(jsonPath("$.identity.email").value("user@example.com"))
                .andExpect(jsonPath("$.identity.passwordHash").doesNotExist());
    }

    @Test
    void emailVerificationIsIdempotentNoContent() throws Exception {
        mockMvc.perform(post("/internal/v1/users/{id}/email-verified", USER_ID)
                        .header("X-Service-Token", SERVICE_TOKEN))
                .andExpect(status().isNoContent());

        verify(userService).markEmailVerified(USER_ID);
    }

    @Test
    void kycMetadataIsProtectedByTheSameServiceToken() throws Exception {
        given(kycService.requireLatestPassport(USER_ID)).willReturn(new KycMetadata(KYC_ID, USER_ID,
                "passport", "image/png", 128, "sha256-value", Instant.parse("2026-01-01T00:00:00Z"), null));

        mockMvc.perform(get("/internal/v1/users/{id}/kyc/latest", USER_ID)
                        .header("X-Service-Token", SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(KYC_ID.toString()))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.contentAvailable").value(true));
    }

    private static UserEntity user() {
        return new UserEntity(USER_ID, "user@example.com", "{bcrypt}$2a$10$not-a-real-hash", true,
                Provider.LOCAL, null, Instant.parse("2026-01-01T00:00:00Z"), Set.of(Role.USER));
    }
}
