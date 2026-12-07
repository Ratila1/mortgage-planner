package dev.nosurprise.auth.web;

import dev.nosurprise.auth.config.SecurityConfig;
import dev.nosurprise.auth.service.AuthService;
import dev.nosurprise.auth.service.EmailNotVerifiedException;
import dev.nosurprise.auth.service.InvalidCredentialsException;
import dev.nosurprise.auth.service.LoginLinkService;
import dev.nosurprise.auth.service.LoginResult;
import dev.nosurprise.auth.service.OtpRateLimitExceededException;
import dev.nosurprise.auth.service.RegisterService;
import dev.nosurprise.auth.service.UserBlockedException;
import dev.nosurprise.auth.service.VerificationService;
import dev.nosurprise.auth.service.VerifyTokenInvalidException;
import dev.nosurprise.auth.web.dto.RegisterResponse;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Public auth HTTP contract: 202 + neutral registration answer, refresh token only as an HttpOnly
 * SameSite=Lax cookie scoped to /api/auth, logout clearing it, and the error-code mapping that the
 * frontend depends on (400/401/403/429).
 */
@WebMvcTest(controllers = AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final UUID USER_ID = UUID.fromString("5f1b1c1e-6a0f-4d1d-9a5c-2f7a1a0b9c11");
    private static final String REFRESH_VALUE = USER_ID + ".opaque-refresh-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegisterService registerService;

    @MockitoBean
    private VerificationService verificationService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private LoginLinkService loginLinkService;

    @Test
    void registrationReturnsAcceptedWithTheGenericMessage() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password123"}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(RegisterResponse.GENERIC));

        verify(registerService).register(any());
    }

    @Test
    void emailVerificationReturnsAccessTokenAndSetsRefreshCookie() throws Exception {
        given(verificationService.consume(eq("verify-token"), anyString()))
                .willReturn(new LoginResult("access-jwt", 900, REFRESH_VALUE));

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"verify-token"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", refreshCookie(REFRESH_VALUE)))
                .andExpect(header().string("Set-Cookie", not(containsString("Secure"))))
                .andExpect(jsonPath("$.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken").doesNotExist());
    }

    @Test
    void loginReturnsAccessTokenAndSetsRefreshCookie() throws Exception {
        given(authService.login(eq("user@example.com"), eq("password123"), anyString()))
                .willReturn(new LoginResult("access-jwt", 900, REFRESH_VALUE));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", refreshCookie(REFRESH_VALUE)))
                .andExpect(jsonPath("$.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void logoutExpiresTheRefreshCookie() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE, REFRESH_VALUE)))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", allOf(
                        containsString(AuthController.REFRESH_COOKIE + "="),
                        containsString("Max-Age=0"),
                        containsString("Path=/api/auth"))));

        verify(authService).logout(REFRESH_VALUE);
    }

    @Test
    void logoutWithoutCookieIsIdempotent() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));

        verify(authService).logout(null);
    }

    @Test
    void invalidVerificationTokenIsBadRequest() throws Exception {
        given(verificationService.consume(anyString(), anyString()))
                .willThrow(new VerifyTokenInvalidException());

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"expired"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VERIFY_TOKEN_INVALID"));
    }

    @Test
    void invalidCredentialsAreUnauthorized() throws Exception {
        given(authService.login(anyString(), anyString(), anyString()))
                .willThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void unverifiedEmailIsForbidden() throws Exception {
        given(authService.login(anyString(), anyString(), anyString()))
                .willThrow(new EmailNotVerifiedException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password123"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
    }

    @Test
    void blockedUserIsForbidden() throws Exception {
        given(authService.login(anyString(), anyString(), anyString()))
                .willThrow(new UserBlockedException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password123"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_BLOCKED"));
    }

    @Test
    void rateLimitedLoginLinkRequestIsTooManyRequests() throws Exception {
        willThrow(new OtpRateLimitExceededException("too many login link requests"))
                .given(loginLinkService).requestLoginLink(anyString());

        mockMvc.perform(post("/api/auth/login-link")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com"}
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void invalidRegistrationBodyIsRejectedByValidation() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private static org.hamcrest.Matcher<? super String> refreshCookie(String value) {
        return allOf(
                containsString("refresh_token=" + value),
                containsString("HttpOnly"),
                containsString("SameSite=Lax"),
                containsString("Path=/api/auth"));
    }
}
