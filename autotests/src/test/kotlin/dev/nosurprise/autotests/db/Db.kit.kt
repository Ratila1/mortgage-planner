package dev.nosurprise.autotests.db

import dev.nosurprise.autotests.config.Config
import dev.nosurprise.autotests.support.TestClient
import dev.nosurprise.autotests.support.randomPhone
import dev.nosurprise.autotests.support.uniqueEmail
import io.qameta.allure.Step
import java.math.BigDecimal
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

/** Строка заявки: статус и итог скоринга, как их записал монолит. */
data class ApplicationRow(
    val status: String,
    val scoringStatus: String?,
    val ratingClass: String?,
    val points: Int?,
    val decision: String?,
    val pd: BigDecimal?,
    val rulesVersion: Int?,
)

object Db {

    /** Пароль всех тестовых клиентов. Хэш ниже — тот же, что у засеянных клиентов (R__dev_seed.sql). */
    const val CLIENT_PASSWORD = "Seed12345"
    private const val PASSWORD_HASH = "{bcrypt}\$2a\$10\$7WGfNsuR2/FUWbldHoNnkOMzB30eR67B334oouDRupcq4SBRwef3C"

    private fun connect(): Connection =
        DriverManager.getConnection(Config.dbUrl, Config.dbUser, Config.dbPassword)

    /**
     * Свежий клиент, готовый подать заявку: почта подтверждена, роль USER, фото паспорта есть.
     * Профиль не создаём — его заполнит сама подача заявки.
     */
    @Step("Создать клиента в БД")
    fun createClient(phone: String = randomPhone()): TestClient {
        val userId = UUID.randomUUID()
        val client = TestClient(email = uniqueEmail(), phone = phone)
        val passport = "fake-passport".toByteArray()

        connect().use { c ->
            c.autoCommit = false   // три вставки — одна транзакция: либо всё, либо ничего

            c.prepareStatement(
                "insert into users (id, email, password_hash, email_verified, provider) values (?, ?, ?, true, 'LOCAL')"
            ).use { st ->
                st.setObject(1, userId)
                st.setString(2, client.email)
                st.setString(3, PASSWORD_HASH)
                st.executeUpdate()
            }

            c.prepareStatement("insert into user_roles (user_id, role) values (?, 'USER')").use { st ->
                st.setObject(1, userId)
                st.executeUpdate()
            }

            c.prepareStatement(
                "insert into kyc_documents (id, user_id, type, content, content_type, size_bytes, sha256) " +
                        "values (?, ?, 'PASSPORT', ?, 'image/png', ?, ?)"
            ).use { st ->
                st.setObject(1, UUID.randomUUID())
                st.setObject(2, userId)
                st.setBytes(3, passport)
                st.setInt(4, passport.size)
                st.setString(5, "0".repeat(64))
                st.executeUpdate()
            }

            c.commit()
        }
        return client
    }

    fun application(id: String): ApplicationRow = connect().use { c ->
        c.prepareStatement(
            "select status, scoring_status, rating_class, score_points, scoring_decision, pd, rules_version " +
                    "from loan_applications where id = ?"
        ).use { st ->
            st.setObject(1, UUID.fromString(id))
            st.executeQuery().use { rs ->
                check(rs.next()) { "заявка $id не найдена" }
                ApplicationRow(
                    status = rs.getString("status"),
                    scoringStatus = rs.getString("scoring_status"),
                    ratingClass = rs.getString("rating_class"),
                    points = rs.getObject("score_points") as Int?,
                    decision = rs.getString("scoring_decision"),
                    pd = rs.getBigDecimal("pd"),
                    rulesVersion = rs.getObject("rules_version") as Int?,
                )
            }
        }
    }

    /** Статус последней заявки клиента — для мобильного теста, где id заявки мы не знаем. */
    fun latestApplicationStatus(email: String): String? = connect().use { c ->
        c.prepareStatement(
            "select a.status from loan_applications a join users u on u.id = a.user_id " +
                    "where u.email = ? order by a.created_at desc limit 1"
        ).use { st ->
            st.setString(1, email)
            st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }
}