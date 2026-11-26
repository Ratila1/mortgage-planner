package dev.nosurprise.autotests.ui

import com.codeborne.selenide.WebDriverRunner
import dev.nosurprise.autotests.support.AllureSteps.step
import dev.nosurprise.autotests.support.ProviderStubs
import dev.nosurprise.autotests.support.RedisSupport
import dev.nosurprise.autotests.support.UiSeed
import dev.nosurprise.autotests.support.WireMockSupport
import dev.nosurprise.autotests.ui.pages.ApplicationsPage
import dev.nosurprise.autotests.ui.pages.LoginPage
import dev.nosurprise.autotests.ui.pages.MicroloanApplicationPage
import dev.nosurprise.autotests.ui.pages.MicroloanCalculatorPage
import dev.nosurprise.autotests.ui.pages.NotificationsPage
import io.qameta.allure.Allure
import org.assertj.core.api.Assertions.assertThat
import org.openqa.selenium.OutputType
import org.openqa.selenium.TakesScreenshot
import java.io.ByteArrayInputStream

/**
 * Сценарий подтверждения телефона кодом из SMS, общий для T4 (Chrome) и T5 (мобильный Chrome).
 * Отличаются только драйвер и адрес стенда, поэтому шаги, Page Objects и скриншоты живут здесь
 * в одном экземпляре: тест настраивает браузер и вызывает [run].
 *
 * <p>Актуальный фронт подтверждает телефон в форме подачи заявки: без верного кода заявка не уходит,
 * а договор считается подписанным при подаче (`signedAtSubmit`), поэтому после одобрения заём
 * выдаётся сразу — без второго кода и без панели подписи в уведомлении.
 *
 * <p>Данные готовятся в обход UI ([UiSeed]): регистрация, подтверждённая почта, профиль с телефоном,
 * фото паспорта и админ для одобрения. В браузере проверяется только то, что относится к SMS.
 */
object PhoneVerificationScenario {

    fun run() {
        val applicant = UiSeed.applicant()
        // SMS уходит в WireMock: стенд работает в профиле twilio, и без стаба код не доедет.
        WireMockSupport.reset()
        ProviderStubs.stubTwilioSuccess(applicant.phone)

        step("Логин: ${applicant.email}") {
            LoginPage().open().login(applicant.email, applicant.password)
        }

        step("Калькулятор → «Оформить заявку»") {
            MicroloanCalculatorPage().open().startApplication()
        }

        val page = step("Форма подачи: профиль подставлен из /api/me/profile") {
            MicroloanApplicationPage().shouldBePrefilled(applicant.phone)
        }
        screenshot("Форма подачи заявки с панелью подтверждения телефона")

        step("Нажать «Подтвердить телефон»") { page.requestCode() }
        step("Проверить подсказку об отправке и кулдаун кнопки") { page.shouldShowCodeSent() }
        screenshot("Код отправлен, кнопка в кулдауне 60 с")

        val code = step("Дождаться DELIVERED и прочитать OTP из Redis") {
            val smsId = UiSeed.awaitDeliveredSms(applicant.phone)
            assertThat(ProviderStubs.twilioCalls(applicant.phone))
                .describedAs("SMS ушла через провайдера (стаб Twilio)")
                .isNotEmpty()
            RedisSupport.code(smsId)
        }
        assertThat(code).describedAs("код из SMS").matches("\\d{6}")

        step("Ввести код и нажать «Подтвердить и отправить»") { page.enterCode(code).confirmAndSubmit() }
        step("Проверить, что заявка ушла и открылись «Мои заявки»") { page.shouldBeSubmitted() }
        screenshot("Телефон подтверждён, заявка отправлена")

        // Заявку создал браузер: id берём из API, чтобы одобрить её от админа.
        val applicationId = step("Найти созданную заявку в API") { UiSeed.findApplicationId(applicant) }
        step("Дождаться скоринга и одобрить заявку админом") {
            UiSeed.approveAndAwaitActive(applicant, applicationId)
        }
        step("Дождаться уведомления LOAN_ISSUED") { UiSeed.awaitIssuedNotification(applicant) }

        step("Проверить «Мои заявки»: заём выдан, договор можно скачать") {
            ApplicationsPage().open().shouldShowIssuedLoan()
        }
        screenshot("Заём выдан: договор подписан при подаче")

        step("Проверить уведомление «Заём выдан»") {
            NotificationsPage().open().shouldShowIssuedLoan()
        }
        screenshot("Уведомление «Заём выдан»")

        step("Проверить phone_verified_at в БД") {
            assertThat(UiSeed.phoneVerifiedAt(applicant.phone))
                .describedAs("customer_profile.phone_verified_at для ${applicant.phone}")
                .isNotNull()
        }
    }

    /** Скриншот снимается с текущего драйвера: у Selenide и у Appium это один и тот же WebDriver. */
    private fun screenshot(name: String) {
        val bytes = (WebDriverRunner.getWebDriver() as TakesScreenshot)
            .getScreenshotAs(OutputType.BYTES)
        Allure.addAttachment(name, "image/png", ByteArrayInputStream(bytes), ".png")
    }
}
