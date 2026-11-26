package dev.nosurprise.autotests.support

import com.google.gson.JsonObject
import dev.nosurprise.autotests.support.AllureSteps.step
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import java.sql.Timestamp
import java.time.Duration
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Подготовка данных для T4. Всё, что не относится к подтверждению телефона, делается в обход UI:
 * регистрация, подтверждение почты, профиль с телефоном, фото паспорта и роль админа.
 *
 * <p>Почему не готовый админ из окружения: сидинг создаёт своего пользователя с ролью ADMIN,
 * чтобы тест не зависел от `APP_ADMIN_PASSWORD` в `.env`. Пароль своего пользователя тест знает,
 * поэтому оба логина (заявитель и админ) — обычные `POST /api/auth/login`.
 *
 * <p>Почта подтверждается UPDATE'ом в БД: письмо и Mailpit — не предмет этого теста,
 * а без `email_verified` backend не пустит логиниться.
 *
 * <p>Профиль заполняется целиком (включая дату рождения, пол, страну и город): их требует и форма
 * подачи, и скоринг (CREDIT_POLICY.md §4). В браузере остаётся только то, ради чего тест написан:
 * код из SMS, отправка заявки и результат после одобрения.
 */
object UiSeed {

    /** Всё, что нужно UI-тесту: логин заявителя, его телефон и логин админа для одобрения. */
    data class Applicant(
        val email: String,
        val password: String,
        val phone: String,
        val adminEmail: String,
        val adminPassword: String,
    )

    private const val PASSWORD = "Autotest-12345"
    private const val READY_TIMEOUT_SECONDS = 60L

    /** e-mail → access-токен: один логин на пользователя за прогон, а не на каждый вызов. */
    private val tokens = ConcurrentHashMap<String, String>()

    /** 1×1 PNG: KYC-валидатор смотрит на сигнатуру файла, содержимое ему не важно. */
    private val PASSPORT_PNG: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    )

    /**
     * Пользователь с подтверждённой почтой, заполненным профилем, загруженным паспортом и отдельный
     * админ. Телефон ещё НЕ подтверждён: это делает браузер в форме подачи заявки.
     */
    fun applicant(): Applicant {
        val backend = ApiClientFactory.backend()
        val suffix = UUID.randomUUID().toString().take(8)
        val email = "ui-applicant-$suffix@autotests.local"
        val adminEmail = "ui-admin-$suffix@autotests.local"
        val phone = Phones.unique()

        step("Сидинг: регистрация заявителя и админа") {
            listOf(email, adminEmail).forEach { mail ->
                val response = backend.register(json("email" to mail, "password" to PASSWORD)).execute()
                assertThat(response.code()).describedAs("POST /api/auth/register ($mail)").isEqualTo(202)
            }
        }

        step("Сидинг: подтверждение почты и роль ADMIN в БД") {
            val verified = SqlSupport.update(
                "update users set email_verified = true where email in (?, ?)",
                listOf(email, adminEmail),
                schema = SqlSupport.BACKEND_SCHEMA,
            )
            assertThat(verified).describedAs("подтверждено пользователей").isEqualTo(2)
            SqlSupport.update(
                "insert into user_roles (user_id, role) select id, 'ADMIN' from users where email = ?",
                listOf(adminEmail),
                schema = SqlSupport.BACKEND_SCHEMA,
            )
        }

        val applicantToken = step("Сидинг: логин заявителя") { token(backend, email) }

        step("Сидинг: профиль с телефоном $phone") {
            val response = backend.saveProfile(bearer(applicantToken), profile(phone)).execute()
            assertThat(response.code()).describedAs("PUT /api/me/profile").isEqualTo(200)
            assertThat(Responses.bodyOf(response).get("phone").asString)
                .describedAs("сохранённый телефон профиля")
                .isEqualTo(phone)
        }

        step("Сидинг: фото паспорта (без него заявку не примут)") {
            val part = MultipartBody.Part.createFormData(
                "file",
                "passport.png",
                PASSPORT_PNG.toRequestBody("image/png".toMediaType()),
            )
            val response = backend.uploadPassport(bearer(applicantToken), part).execute()
            assertThat(response.code()).describedAs("POST /api/me/kyc/passport").isEqualTo(201)
        }

        return Applicant(email, PASSWORD, phone, adminEmail, PASSWORD)
    }

    /**
     * Бэкенд отправляет SMS через sms-verification-service, доставку делает фоновый dispatch:
     * код в Redis появляется сразу, а `verify` до доставки вернёт NOT_READY, поэтому ждём статус.
     */
    fun awaitDeliveredSms(phone: String): UUID {
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(500)).untilAsserted {
            assertThat(latestSmsStatus(phone)).describedAs("статус SMS на $phone").isEqualTo("DELIVERED")
        }
        return SqlSupport.query(
            "select id from sms_request where phone = ? order by created_at desc limit 1",
            listOf(phone),
        ) { rs -> UUID.fromString(rs.getString(1)) }.first()
    }

    /** `customer_profile.phone_verified_at` — доказательство, что подтверждение дошло до БД. */
    fun phoneVerifiedAt(phone: String): Timestamp? = SqlSupport.query(
        "select phone_verified_at from customer_profile where phone = ?",
        listOf(phone),
        schema = SqlSupport.BACKEND_SCHEMA,
    ) { rs -> rs.getTimestamp(1) }.firstOrNull()

    /**
     * Админская часть сценария: находит заявку, которую создал браузер, и доводит её до выдачи.
     *
     * <p>approve разрешён только после скоринга (иначе бэк ответит 409 SCORING_REQUIRED),
     * а договор для подписанной при подаче заявки активируется сам — второй код не нужен.
     * Уведомление LOAN_ISSUED создаёт отдельный consumer, поэтому его тоже ждём здесь: иначе
     * страница уведомлений может открыться раньше события ACTIVE.
     */
    fun approveAndAwaitIssued(applicant: Applicant) {
        val backend = ApiClientFactory.backend()
        val token = token(backend, applicant.email)
        val adminToken = token(backend, applicant.adminEmail)

        val applicationId = step("Найти заявку, созданную браузером") { awaitFirstApplication(backend, token) }
        step("Ждём результат скоринга из credit-policy") { awaitScored(backend, adminToken, applicationId) }

        step("Одобрение админом") {
            val card = Responses.bodyOf(backend.adminApplication(bearer(adminToken), applicationId.toString()).execute())
            val approved = backend.approve(
                bearer(adminToken),
                applicationId.toString(),
                json("version" to card.get("version").asLong),
            ).execute()
            assertThat(approved.code())
                .describedAs("POST /api/admin/loan-applications/{id}/approve")
                .isEqualTo(200)
            assertThat(Responses.bodyOf(approved).get("status").asString).isEqualTo("APPROVED")
        }

        step("Ждём ACTIVE: договор готов, подпись при подаче уже есть") {
            await().atMost(Duration.ofSeconds(READY_TIMEOUT_SECONDS)).pollInterval(Duration.ofSeconds(1)).untilAsserted {
                val card = Responses.bodyOf(backend.application(bearer(token), applicationId.toString()).execute())
                assertThat(card.get("status").asString)
                    .describedAs("статус заявки $applicationId")
                    .isEqualTo("ACTIVE")
            }
        }

        step("Ждём уведомление LOAN_ISSUED") {
            await().atMost(Duration.ofSeconds(READY_TIMEOUT_SECONDS)).pollInterval(Duration.ofSeconds(1)).untilAsserted {
                val notifications = backend.notifications(bearer(token)).execute().body()
                    ?: throw AssertionError("GET /api/notifications вернул пустое тело")
                assertThat(notifications.map { it.asJsonObject.get("type").asString })
                    .describedAs("уведомления пользователя")
                    .contains("LOAN_ISSUED")
            }
        }
    }

    /** Заявку создал браузер: ждём, пока она появится в списке клиента (свежие — первыми). */
    private fun awaitFirstApplication(backend: BackendApi, token: String): UUID {
        var id: UUID? = null
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted {
            val items = Responses.bodyOf(backend.myApplications(bearer(token), 0, 100).execute()).getAsJsonArray("items")
            assertThat(items).describedAs("GET /api/loans/applications").isNotEmpty()
            id = UUID.fromString(items[0].asJsonObject.get("id").asString)
        }
        return checkNotNull(id) { "GET /api/loans/applications вернул пустой список" }
    }

    private fun awaitScored(backend: BackendApi, adminToken: String, applicationId: UUID) {
        await().atMost(Duration.ofSeconds(READY_TIMEOUT_SECONDS)).pollInterval(Duration.ofSeconds(1)).untilAsserted {
            val card = Responses.bodyOf(backend.adminApplication(bearer(adminToken), applicationId.toString()).execute())
            val scoring = card.get("scoring")
            assertThat(scoring == null || scoring.isJsonNull)
                .describedAs("скоринг заявки $applicationId (credit-policy недоступна?)")
                .isFalse()
            assertThat(scoring.asJsonObject.get("status").asString)
                .describedAs("статус скоринга заявки $applicationId")
                .isIn("COMPLETED", "NOT_CALCULATED")
        }
    }

    private fun latestSmsStatus(phone: String): String? = SqlSupport.query(
        "select status from sms_request where phone = ? order by created_at desc limit 1",
        listOf(phone),
    ) { rs -> rs.getString(1) }.firstOrNull()

    /** Токен на e-mail: сценарий ходит в API несколько раз, и логин на каждый запрос не нужен. */
    private fun token(backend: BackendApi, email: String): String = tokens.computeIfAbsent(email) {
        val response = backend.login(json("email" to email, "password" to PASSWORD)).execute()
        assertThat(response.code()).describedAs("POST /api/auth/login ($email)").isEqualTo(200)
        Responses.bodyOf(response).get("accessToken").asString
    }

    /** Отчество не отправляем: backend принимает его отсутствие, а null-ы Gson выкидывает сам. */
    private fun profile(phone: String): JsonObject = json(
        "lastName" to "Тестов",
        "firstName" to "Авто",
        "phone" to phone,
        "monthlyIncome" to 2500.5,
        // Обязательны и для формы, и для скоринга (CREDIT_POLICY.md §4).
        "birthDate" to "1990-05-10",
        "sex" to "MALE",
        "country" to "BY",
        "city" to "Минск",
    )

    /** Плоский JSON без null-ов: Retrofit не принимает Map с wildcard, а DTO чужого контракта не нужны. */
    private fun json(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject().apply {
        pairs.forEach { (key, value) ->
            when (value) {
                null -> Unit
                is String -> addProperty(key, value)
                is Number -> addProperty(key, value)
                is Boolean -> addProperty(key, value)
                is JsonObject -> add(key, value)
                else -> throw IllegalArgumentException("Неподдерживаемое значение для '$key': ${value::class}")
            }
        }
    }

    private fun bearer(token: String) = "Bearer $token"
}
