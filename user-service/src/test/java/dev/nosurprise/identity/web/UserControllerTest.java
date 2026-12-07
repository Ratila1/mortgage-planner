package dev.nosurprise.identity.web;

import dev.nosurprise.config.SecurityConfig;
import dev.nosurprise.identity.Provider;
import dev.nosurprise.identity.Role;
import dev.nosurprise.identity.UserEntity;
import dev.nosurprise.identity.UserService;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/me contract: the authenticated subject is the user id, only public fields leave the
 * service, and a deleted account maps to 401 instead of leaking that the token was valid.
 * Security is the real SecurityConfig chain; the JWT is supplied by spring-security-test, so the
 * test never needs a decoder or a network JWKS fetch.
 */
@WebMvcTest(controllers = UserController.class, properties = {
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:1/.well-known/jwks.json",
        "app.jwt.issuer=nosurprise-auth",
        "app.jwt.audience=nosurprise-api"
})
@Import(SecurityConfig.class)
class UserControllerTest {

    private static final UUID USER_ID = UUID.fromString("5f1b1c1e-6a0f-4d1d-9a5c-2f7a1a0b9c11");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void returnsOnlyPublicFieldsForTheAuthenticatedUser() throws Exception {
        given(userService.findById(USER_ID)).willReturn(Optional.of(user()));

        mockMvc.perform(get("/api/me").with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.roles.length()").value(1))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.provider").doesNotExist())
                .andExpect(jsonPath("$.providerId").doesNotExist())
                .andExpect(jsonPath("$.blocked").doesNotExist())
                .andExpect(jsonPath("$.createdAt").doesNotExist());
    }

    @Test
    void deletedAccountIsUnauthorized() throws Exception {
        given(userService.findById(USER_ID)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/me").with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void nonUuidSubjectIsUnauthorizedWithoutTouchingTheDirectory() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(token -> token.subject("not-a-uuid"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(userService);
    }

    @Test
    void missingAccessTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(userService);
    }

    private static UserEntity user() {
        return new UserEntity(USER_ID, "user@example.com", "{bcrypt}$2a$10$not-a-real-hash", true,
                Provider.LOCAL, null, Instant.parse("2026-01-01T00:00:00Z"), Set.of(Role.USER));
    }
}
