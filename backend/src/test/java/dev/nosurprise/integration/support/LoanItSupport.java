package dev.nosurprise.integration.support;

import dev.nosurprise.loan.application.LoanApplication;
import dev.nosurprise.loan.application.LoanApplicationRepository;
import dev.nosurprise.loan.scoring.ScoringCompleted;
import dev.nosurprise.loan.scoring.ScoringResultService;
import dev.nosurprise.common.profile.ProfileData;
import dev.nosurprise.common.profile.Sex;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import dev.nosurprise.smsclient.SmsClient;
import dev.nosurprise.smsclient.dto.SmsResponse;
import dev.nosurprise.smsclient.dto.VerifyResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Общие шаги integration-тестов микрозаймов: клиент с профилем, подтверждённым телефоном и паспортом,
 * подача, решения админа, ожидание асинхронных шагов (outbox → RabbitMQ → consumer-ы).
 * Account data lives in the in-memory User service ({@link TestUserClient}) because profile, phone
 * verification and KYC moved there; SMS is still issued through a mocked SmsClient.
 */
public abstract class LoanItSupport extends AbstractIntegrationTest {

    /** Seed V14: «До зарплаты», 100–1000 BYN, 7–14 дней, 1 % в день, модификатор 20. */
    public static final String SALARY_TYPE_ID = "a2222222-2222-2222-2222-222222222222";
    public static final String PASSWORD = "Strong-pass-123";
    public static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    protected static final Duration ASYNC = Duration.ofSeconds(30);

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected MongoTemplate mongo;

    @Autowired
    protected LoanApplicationRepository loanApplications;

    @Autowired
    protected ScoringResultService scoringResults;

    @MockitoBean
    protected SmsClient smsClient;

    private final Map<UUID, String> smsCodeById = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> smsVerifyAttempts = new ConcurrentHashMap<>();
    private final Map<String, String> smsCodeByPhone = new ConcurrentHashMap<>();

    /** Совпадает с sms.max-verify-attempts в sms-verification-service (MICROLOANS §3.10: 3 попытки). */
    private static final int MAX_VERIFY_ATTEMPTS = 3;

    @BeforeEach
    void stubSmsClient() {
        Mockito.when(smsClient.createSms(ArgumentMatchers.anyString(), ArgumentMatchers.anyString()))
            .thenAnswer(inv -> {
                UUID smsId = UUID.randomUUID();
                String phone = (String) inv.getArgument(1);
                String code = String.format("%06d", 100000 + (int) (Math.random() * 900000));
                smsCodeById.put(smsId, code);
                smsCodeByPhone.put(phone, code);
                return SmsResponse.builder().id(smsId).status("IN_PROGRESS").attempts(0)
                    .createdAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
            });
        Mockito.when(smsClient.verify(ArgumentMatchers.any(UUID.class), ArgumentMatchers.anyString()))
            .thenAnswer(inv -> {
                UUID smsId = (UUID) inv.getArgument(0);
                String code = (String) inv.getArgument(1);
                String expected = smsCodeById.get(smsId);
                int used = smsVerifyAttempts.getOrDefault(smsId, 0);
                if (used >= MAX_VERIFY_ATTEMPTS) {
                    return VerifyResponse.builder().verified(false).reason("TOO_MANY_ATTEMPTS").build();
                }
                smsVerifyAttempts.put(smsId, used + 1);
                boolean ok = expected != null && expected.equals(code);
                return VerifyResponse.builder().verified(ok).reason(ok ? null : "INVALID_CODE").build();
            });
    }

    protected String lastCode(String phone) {
        String code = smsCodeByPhone.get(phone);
        if (code == null) {
            throw new AssertionError("SMS na " + phone + " ne otpravilos");
        }
        return code;
    }

    /** Клиент: зарегистрирован, профиль заполнен, телефон подтверждён, паспорт загружен. */
    protected Client readyClient(String prefix) {
        AuthFixture.Account account = auth.registerAndVerify(prefix, PASSWORD);
        String phone = "+37529" + String.format("%07d", Math.abs(account.id().hashCode()) % 10_000_000);
        Client client = new Client(account, phone);
        testUsers.saveProfile(client.id(), profileData(phone, "2000.00"));
        testUsers.markPhoneVerified(client.id());
        testUsers.uploadPassport(client.id(), PNG);
        return client;
    }

    protected void verifyPhone(Client client) {
        testUsers.markPhoneVerified(client.id());
    }

    /** Пауза 60 с между SMS — бизнес-правило §4.4; в тестах её снимаем, чтобы не ждать. */
    protected void clearSmsCooldown(Client client) {
        redis.delete("phone-otp-cooldown:" + client.id());
        redis.delete("sign-otp:cooldown:" + client.id());
    }

    protected String adminToken() {
        return auth.loginExisting(ADMIN_EMAIL, ADMIN_PASSWORD).accessToken();
    }

    protected static ProfileData profileData(String phone, String income) {
        return new ProfileData("Иванов", "Иван", "Иванович", phone, new BigDecimal(income),
                LocalDate.of(1990, 5, 10), Sex.MALE, "BY", "Минск");
    }

    protected static String profileJson(String phone, String income) {
        return "{\"lastName\":\"Иванов\",\"firstName\":\"Иван\",\"middleName\":\"Иванович\",\"phone\":\"" + phone
                + "\",\"monthlyIncome\":\"" + income + "\",\"birthDate\":\"1990-05-10\",\"sex\":\"MALE\","
                + "\"country\":\"BY\",\"city\":\"Минск\"}";
    }

    protected static String submitJson(String phone, String amount, int termDays) {
        return "{\"loanTypeId\":\"" + SALARY_TYPE_ID + "\",\"amount\":\"" + amount + "\",\"termDays\":" + termDays
                + ",\"profile\":" + profileJson(phone, "2000.00") + "}";
    }

    protected ResponseEntity<String> submit(Client client) {
        return api.postJson("/api/loans/applications", submitJson(client.phone(), "500.00", 10), client.token());
    }

    protected JsonNode submitOk(Client client) {
        ResponseEntity<String> response = submit(client);
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.CREATED);
        return json(response);
    }

    /** Одобрение: credit-policy в этих тестах имитируется результатом с RECOMMEND. */
    protected JsonNode approve(String adminToken, JsonNode application) {
        completeScoring(id(application), "RECOMMEND");
        long version = adminCard(adminToken, id(application)).get("version").asLong();
        ResponseEntity<String> response = api.postJson("/api/admin/loan-applications/" + id(application) + "/approve",
                "{\"version\":" + version + "}", adminToken);
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return json(response);
    }

    /** Ответ credit-policy на текущий запрос скоринга заявки (CREDIT_POLICY.md §8.2). */
    protected void completeScoring(String applicationId, String decision) {
        LoanApplication application = loanApplications.findById(UUID.fromString(applicationId)).orElseThrow();
        boolean reject = "AUTO_REJECT".equals(decision);
        scoringResults.apply(new ScoringCompleted(UUID.randomUUID(), Instant.now(),
                application.getScoringRequestId(), application.getId(), "COMPLETED",
                new BigDecimal(reject ? "0.2000" : "0.7000"), reject ? 80 : 280, reject ? "E1" : "B2",
                new BigDecimal(reject ? "0.468750" : "0.019412"), decision, List.of(), 1));
    }

    protected JsonNode adminCard(String adminToken, String applicationId) {
        ResponseEntity<String> response = api.get("/api/admin/loan-applications/" + applicationId, adminToken);
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return json(response);
    }

    protected JsonNode reject(String adminToken, JsonNode application, String reason) {
        ResponseEntity<String> response = api.postJson("/api/admin/loan-applications/" + id(application) + "/reject",
                "{\"reason\":\"" + reason + "\",\"version\":" + application.get("version").asLong() + "}", adminToken);
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return json(response);
    }

    protected JsonNode getApplication(Client client, String applicationId) {
        ResponseEntity<String> response = api.get("/api/loans/applications/" + applicationId, client.token());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return json(response);
    }

    /** Договор генерируется асинхронно после одобрения. */
    protected JsonNode awaitContract(Client client, String applicationId) {
        await().atMost(ASYNC).until(() -> getApplication(client, applicationId).get("documents").size() == 1);
        return getApplication(client, applicationId).get("documents").get(0);
    }

    /** Заявки, подписанные при подаче, активируются сами после договора; ручной endpoint для них закрыт. */
    protected JsonNode sign(Client client, String applicationId) {
        await().atMost(ASYNC).until(() -> "ACTIVE".equals(getApplication(client, applicationId)
                .get("status").asString()));
        return getApplication(client, applicationId);
    }

    protected org.bson.Document creditHistory(String applicationId) {
        return mongo.findById(UUID.fromString(applicationId), org.bson.Document.class, "credit_history");
    }

    protected int notifications(UUID userId, String type) {
        Integer count = jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = ?",
                Integer.class, userId, type);
        return count == null ? 0 : count;
    }

    protected int loanEvents(String applicationId, String type) {
        Integer count = jdbc.queryForObject("select count(*) from loan_events where application_id = ?::uuid "
                + "and type = ?", Integer.class, applicationId, type);
        return count == null ? 0 : count;
    }

    protected JsonNode json(ResponseEntity<String> response) {
        return objectMapper.readTree(response.getBody());
    }

    protected static String id(JsonNode node) {
        return node.get("id").asString();
    }

    protected static String code(ResponseEntity<String> response, ObjectMapper mapper) {
        return mapper.readTree(response.getBody()).get("code").asString();
    }

    public record Client(AuthFixture.Account account, String phone) {
        public UUID id() {
            return account.id();
        }

        public String token() {
            return account.accessToken();
        }
    }
}
