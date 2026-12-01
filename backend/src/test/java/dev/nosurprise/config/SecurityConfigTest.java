package dev.nosurprise.config;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Защита роутов core (§7): публичные — /api/calc/**, /api/offers, GET /api/loan-types,
 * POST /api/loans/quote, /actuator/health/**; /api/admin/** — ROLE_ADMIN; остальное —
 * аутентифицированные. Auth-роуты переехали в auth-service и публичными больше не являются.
 * 401/403 — ProblemDetail с code. Реальный SecurityFilterChain через WebApplicationContextRunner
 * (без БД/Mongo/Redis/Rabbit); JWT-аутентификация — постпроцессор spring-security-test.
 * Контроллеры в срезе не зарегистрированы, поэтому «прошёл security» = 404 (нет handler-а).
 */
class SecurityConfigTest {

    private static final String JWK_SET_URI = "https://auth.example.test/api/auth/.well-known/jwks.json";

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withPropertyValues(jwtProperties())
            .withBean(tools.jackson.databind.ObjectMapper.class)
            .withUserConfiguration(SecurityConfig.class);

    private static String[] jwtProperties() {
        return new String[]{
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=" + JWK_SET_URI,
                "app.jwt.issuer=nosurprise-auth",
                "app.jwt.audience=nosurprise-api"};
    }

    private static MockMvc mockMvc(WebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    @DisplayName("без JWT: защищённый роут → 401 ProblemDetail code=UNAUTHORIZED")
    void unauthorizedWithoutJwt() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(get("/api/scenarios"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().string(Matchers.containsString("\"code\":\"UNAUTHORIZED\"")))
                    .andExpect(content().string(Matchers.containsString("\"status\":401")));
            mockMvc.perform(post("/api/scenarios")).andExpect(status().isUnauthorized());
        });
    }

    @Test
    @DisplayName("JWT с ролью USER на /api/admin/** → 403 ProblemDetail code=FORBIDDEN")
    void nonAdminForbiddenOnAdminRoutes() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(get("/api/admin/offers")
                            .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(Matchers.containsString("\"code\":\"FORBIDDEN\"")))
                    .andExpect(content().string(Matchers.containsString("\"status\":403")));
        });
    }

    @Test
    @DisplayName("ROLE_ADMIN проходит на /api/admin/** (security пропускает → нет контроллера → 404)")
    void adminAllowedOnAdminRoutes() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(get("/api/admin/offers")
                            .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                    .andExpect(status().isNotFound());
        });
    }

    @Test
    @DisplayName("валидный JWT открывает защищённый роут (/api/scenarios → 404, security пройден)")
    void validJwtAllowsProtectedRoute() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(get("/api/scenarios").with(jwt())).andExpect(status().isNotFound());
        });
    }

    @Test
    @DisplayName("публичные роуты без JWT: /api/calc/**, /api/offers, /api/loans/quote, /actuator/health/** → 404")
    void publicRoutesAllowedWithoutJwt() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(post("/api/calc")).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/offers")).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/loans/quote")).andExpect(status().isNotFound());
            mockMvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
        });
    }

    @Test
    @DisplayName("переехавшие auth/user-роуты больше не публичны: без JWT → 401")
    void movedUserRoutesRequireAuthentication() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(post("/api/auth/login")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        });
    }

    @Test
    @DisplayName("/actuator/prometheus — НЕ публичный: без JWT → 401")
    void prometheusRequiresAuthentication() {
        runner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        });
    }

    @Test
    @DisplayName("METRICS_USER/PASSWORD заданы: basic-доступ к метрикам, неверный пароль → 401")
    void metricsWithBasicCredentials() {
        WebApplicationContextRunner metricsRunner = new WebApplicationContextRunner()
                .withPropertyValues(jwtProperties())
                .withPropertyValues(
                        "app.metrics.user=metrics",
                        "app.metrics.password=metrics-pass")
                .withBean(tools.jackson.databind.ObjectMapper.class)
                .withUserConfiguration(SecurityConfig.class);
        metricsRunner.run(context -> {
            MockMvc mockMvc = mockMvc(context);
            mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/actuator/prometheus").with(httpBasic("metrics", "wrong")))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(get("/actuator/prometheus").with(httpBasic("metrics", "metrics-pass")))
                    .andExpect(status().isNotFound()); // security пройден, контроллера нет
            mockMvc.perform(get("/actuator/health")).andExpect(status().isNotFound()); // health не тронут
        });
    }
}
