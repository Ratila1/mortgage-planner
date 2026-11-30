package dev.nosurprise.autotests.tests

import com.codeborne.selenide.Condition.disabled
import com.codeborne.selenide.Condition.enabled
import com.codeborne.selenide.Condition.text
import com.codeborne.selenide.Configuration
import com.codeborne.selenide.Selenide
import com.codeborne.selenide.logevents.SelenideLogger
import dev.nosurprise.autotests.config.Config
import dev.nosurprise.autotests.db.Db
import dev.nosurprise.autotests.stubs.BlacklistStub
import dev.nosurprise.autotests.support.Steps
import dev.nosurprise.autotests.ui.pages.AdminApplicationsPage
import dev.nosurprise.autotests.ui.pages.LoginPage
import io.qameta.allure.selenide.AllureSelenide
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Test 4: Guess what?")
class AdminScoringUITest {

    companion object {
        @JvmStatic
        @BeforeAll
        private fun setUpBrowser() {
            Configuration.baseUrl = Config.baseUrl
            Configuration.browserSize = "1600x1000"
            Configuration.timeout = 10_000
            Configuration.headless = Config.headless
            SelenideLogger.addListener("allure", AllureSelenide().screenshots(true).savePageSource(false))
        }
    }

    @AfterEach
    fun tearDown() {
        Selenide.closeWebDriver()
        BlacklistStub.reset()
    }

    @Test
    @DisplayName("Класс, скорбалл и решение в админке совпадают с БД; одобрить можно")
    fun `admin sees scoring in application card`() {
        val client = Db.createClient()
        val applicationId = Steps.submitApplication(client)
        val scoring = Steps.awaitForScoring(applicationId)

        LoginPage().open().loginAs(Config.adminEmail, Config.adminPassword)
        val page = AdminApplicationsPage().open()
        val row = page.findSingleRow(client.phone)

        row.shouldHave(text(scoring.ratingClass!!))
        page.approveButton(row).shouldBe(enabled)

        val card = page.openCard(row)
        card.shouldHave(
            text("${scoring.points} из 400"),
            text("рекомендовано"),
        )
    }

    @Test
    @DisplayName("Пока скоринга нет, кнопка «Одобрить» неактивна")
    fun `approve is disabled while scoring is pending`() {
        val client = Db.createClient()
        BlacklistStub.fails(client.phone)
        Steps.submitApplication(client)

        LoginPage().open().loginAs(Config.adminEmail, Config.adminPassword)
        val page = AdminApplicationsPage().open()
        val row = page.findSingleRow(client.phone)

        row.shouldHave(text("считается"))
        page.approveButton(row).shouldBe(disabled)
    }




}
