package dev.nosurprise.autotests.support

import dev.nosurprise.autotests.api.ApiClient
import dev.nosurprise.autotests.api.AuthApi
import dev.nosurprise.autotests.api.LoanApi
import dev.nosurprise.autotests.api.dto.LoginRequest
import dev.nosurprise.autotests.api.dto.ProfileRequest
import dev.nosurprise.autotests.api.dto.SubmitApplicationRequest
import dev.nosurprise.autotests.config.Config
import dev.nosurprise.autotests.db.ApplicationRow
import dev.nosurprise.autotests.db.Db
import io.qameta.allure.Step
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate

object Steps {

    const val LOAN_TYPE_ID = "a1111111-1111-1111-1111-111111111111"

    private val authApi = ApiClient.create(AuthApi::class.java)
    private val loanApi = ApiClient.create(LoanApi::class.java)

    @Step("Войти: {email}")
    fun login(email: String, password: String): String{
        val response = authApi.login(LoginRequest(email, password)).execute()
        assertThat(response.code()).`as`("вход $email").isEqualTo(200)
        return "Bearer " + response.body()!!.accessToken
    }

    fun loginAdmin(): String = login(Config.adminEmail, Config.adminPassword)

    @Step("Подать заявку на микрозайм")
    fun submitApplication(client: TestClient): String{
        val token = login(client.email, Db.CLIENT_PASSWORD)
        val request = SubmitApplicationRequest(
            loanTypeId = LOAN_TYPE_ID,
            amount = BigDecimal("1500.00"),
            termDays = 14,
            profile = ProfileRequest(
                lastName = client.lastName,
                firstName = client.firstName,
                middleName = null,
                phone = client.phone,
                monthlyIncome = BigDecimal("2000.00"),
                birthDate = LocalDate.now().minusYears(45).minusDays(10).toString(),
                sex = client.sex,
                country = "BY",
                city = client.city,
            ),
        )
        val response = loanApi.submit(token, request).execute()
        assertThat(response.code()).`as`("подача заявки").isEqualTo(201)
        return response.body()!!.id
    }

    @Step("дождаться результатов скоринга")
    fun awaitForScoring(applicationId: String): ApplicationRow{
        await()
            .atMost(Duration.ofSeconds(30))
            .pollInterval(Duration.ofSeconds(1))
            .until {Db.application(applicationId).scoringStatus != "PENDING"}
        return Db.application(applicationId)
    }

}