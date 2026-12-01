package dev.nosurprise.integration.support;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * База integration-тестов: полный Spring Boot context на реальной инфраструктуре
 * (Testcontainers), без моков. Auth и User — внешние сервисы: токены подписываются
 * тестовым RSA-ключом ({@link TestJwt}), а UserClient заменён in-memory
 * {@link TestUserClient}. Помечена {@code @Tag("integration")}, поэтому обычный
 * {@code gradle test} её не запускает и Docker не требует.
 * HTTP-запросы идут напрямую в backend на случайном порту (не через nginx).
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestIntegrationConfig.class)
public abstract class AbstractIntegrationTest {

    /** HS256 secret for the SMS service token; SMS itself is mocked in loan tests. */
    public static final String SMS_SERVICE_JWT_SECRET = "integration-test-sms-secret-at-least-32-characters";

    /** Seed-офферы (V5): Rabbit-тесты меняют их ставки — каждый тест-класс должен начинать с seed-состояния. */
    public static final String AURORA_OFFER_ID = "11111111-1111-1111-1111-111111111111";
    public static final String BOREAS_OFFER_ID = "22222222-2222-2222-2222-222222222222";
    public static final String AURORA_SEED_RATE = "9.50";
    public static final String BOREAS_SEED_RATE = "10.20";

    /** Admin no longer exists in core: AuthFixture mints an ADMIN token for this email locally. */
    public static final String ADMIN_EMAIL = "it-admin@nosurprise.test";
    public static final String ADMIN_PASSWORD = "Admin-pass-123";

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected StringRedisTemplate redis;

    /** In-memory User service; a test sets profile/KYC/blocked state here instead of calling moved endpoints. */
    @Autowired
    protected TestUserClient testUsers;

    @LocalServerPort
    protected int port;

    protected ApiClient api;

    protected AuthFixture auth;

    @BeforeEach
    void createApiClient() {
        api = new ApiClient(port);
    }

    @BeforeEach
    void resetTestUserDirectory() {
        testUsers.reset();
        auth = new AuthFixture(testUsers);
    }

    /**
     * Ставки офферов — разделяемое состояние в Postgres: класс, меняющий ставку
     * (Rabbit-цепочка), ломает соседние классы (PdfFlow, Smoke), которые создают
     * сценарии/проверяют seed при 9.50. Возвращаем seed-ставки перед каждым тестом.
     */
    @BeforeEach
    void resetSeedOfferRates() {
        jdbc.update("update bank_offers set rate = cast(? as numeric), updated_at = now() "
                + "where id = cast(? as uuid)", AURORA_SEED_RATE, AURORA_OFFER_ID);
        jdbc.update("update bank_offers set rate = cast(? as numeric), updated_at = now() "
                + "where id = cast(? as uuid)", BOREAS_SEED_RATE, BOREAS_OFFER_ID);
        redis.delete("offers:all");
    }

    @DynamicPropertySource
    static void infrastructureProperties(DynamicPropertyRegistry registry) {
        StartupLogCapture.install();

        registry.add("spring.datasource.url", TestContainersEnvironment.POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", TestContainersEnvironment.POSTGRES::getUsername);
        registry.add("spring.datasource.password", TestContainersEnvironment.POSTGRES::getPassword);

        registry.add("spring.mongodb.uri", () -> TestContainersEnvironment.MONGO.getConnectionString() + "/nosurprise");

        registry.add("spring.data.redis.host", TestContainersEnvironment.REDIS::getHost);
        registry.add("spring.data.redis.port",
                () -> TestContainersEnvironment.REDIS.getMappedPort(6379));

        registry.add("spring.rabbitmq.host", TestContainersEnvironment.RABBIT::getHost);
        registry.add("spring.rabbitmq.port", () -> TestContainersEnvironment.RABBIT.getAmqpPort());
        registry.add("spring.rabbitmq.username", TestContainersEnvironment.RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", TestContainersEnvironment.RABBIT::getAdminPassword);

        registry.add("spring.mail.host", TestContainersEnvironment.MAILPIT::getHost);
        registry.add("spring.mail.port", () -> TestContainersEnvironment.MAILPIT.getMappedPort(1025));

        registry.add("app.base-url", () -> "http://localhost:8080");
        // RS256/JWKS of auth-service is not started: tests sign tokens themselves and the primary
        // JwtDecoder from TestIntegrationConfig verifies them with the test public key.
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "https://auth.invalid/api/auth/.well-known/jwks.json");
        registry.add("app.jwt.issuer", () -> TestJwt.ISSUER);
        registry.add("app.jwt.audience", () -> TestJwt.AUDIENCE);
        // The SMS service JWT is still HS256 and is minted when a real SmsClient bean exists.
        registry.add("app.sms-client.service-jwt-secret", () -> SMS_SERVICE_JWT_SECRET);

        // Rate limit не должен мешать интеграционным сценариям.
        registry.add("app.ratelimit.calc.anonymous-per-minute", () -> 1000);
        registry.add("app.ratelimit.calc.authenticated-per-minute", () -> 1000);
    }
}
