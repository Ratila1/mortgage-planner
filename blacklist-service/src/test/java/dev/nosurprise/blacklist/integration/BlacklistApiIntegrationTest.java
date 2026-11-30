package dev.nosurprise.blacklist.integration;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Сервис чёрного списка целиком (BLACKLIST.md §4–5): админ ведёт записи по JWT монолита,
 * сервисы проверяют по X-Service-Key; чужие учётные данные на чужом API не работают.
 */
@Tag("integration")
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {"app.blacklist.jwt-secret=" + BlacklistApiIntegrationTest.SECRET,
        "app.blacklist.service-key=" + BlacklistApiIntegrationTest.SERVICE_KEY})
class BlacklistApiIntegrationTest {

    static final String SECRET = "integration-secret-integration-secret-1";
    static final String SERVICE_KEY = "integration-service-key";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void adminAddsEntryServiceSeesItUntilRemoved() throws Exception {
        String admin = token("ADMIN");
        String body = mvc.perform(post("/api/admin/blacklist").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastName\":\"Сидорова\",\"firstName\":\"Алёна\",\"birthDate\":\"1985-03-04\","
                                + "\"reason\":\"подложные документы\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(body).get("id").asString();

        // ё/е и регистр не важны, отчество в записи не указано — любое совпадает.
        JsonNode hit = check("{\"lastName\":\"СИДОРОВА\",\"firstName\":\"алена\",\"middleName\":\"Ивановна\","
                + "\"birthDate\":\"1985-03-04\"}");
        assertThat(hit.get("blacklisted").asBoolean()).isTrue();
        assertThat(hit.get("entryIds").get(0).asString()).isEqualTo(id);
        assertThat(check("{\"lastName\":\"Сидорова\",\"firstName\":\"Алёна\",\"birthDate\":\"1985-03-05\"}")
                .get("blacklisted").asBoolean()).isFalse();

        mvc.perform(delete("/api/admin/blacklist/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        assertThat(check("{\"lastName\":\"Сидорова\",\"firstName\":\"Алёна\",\"birthDate\":\"1985-03-04\"}")
                .get("blacklisted").asBoolean()).isFalse();
    }

    @Test
    void phoneMatch() throws Exception {
        mvc.perform(post("/api/admin/blacklist").header("Authorization", "Bearer " + token("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+375295550001\",\"reason\":\"мошенничество\"}"))
                .andExpect(status().isCreated());
        assertThat(check("{\"phone\":\"+375295550001\"}").get("blacklisted").asBoolean()).isTrue();
        assertThat(check("{\"phone\":\"+375295550002\"}").get("blacklisted").asBoolean()).isFalse();
    }

    @Test
    void internalApiNeedsServiceKeyNotJwt() throws Exception {
        mvc.perform(post("/internal/v1/checks").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_SERVICE_KEY"));
        mvc.perform(post("/internal/v1/checks").header("Authorization", "Bearer " + token("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/internal/v1/checks").header("X-Service-Key", "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminApiNeedsAdminJwtNotServiceKey() throws Exception {
        mvc.perform(get("/api/admin/blacklist").header("X-Service-Key", SERVICE_KEY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/admin/blacklist").header("Authorization", "Bearer " + token("USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/admin/blacklist").header("Authorization", "Bearer " + token("ADMIN")))
                .andExpect(status().isOk());
    }

    private JsonNode check(String body) throws Exception {
        String response = mvc.perform(post("/internal/v1/checks").header("X-Service-Key", SERVICE_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String token(String role) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .issueTime(new Date())
                .expirationTime(new Date(System.currentTimeMillis() + 600_000))
                .claim("roles", List.of(role))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(SECRET.getBytes()));
        return jwt.serialize();
    }
}
