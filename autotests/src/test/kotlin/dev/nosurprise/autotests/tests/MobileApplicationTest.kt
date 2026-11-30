package dev.nosurprise.autotests.tests

import com.codeborne.selenide.Condition.text
import com.codeborne.selenide.Selenide.element
import com.codeborne.selenide.Selenide.elements
import com.codeborne.selenide.Selenide.executeJavaScript
import com.codeborne.selenide.Selenide.open
import com.codeborne.selenide.Selenide.webdriver
import com.codeborne.selenide.WebDriverConditions.urlContaining
import dev.nosurprise.autotests.db.Db
import dev.nosurprise.autotests.mobile.MobileDriver
import dev.nosurprise.autotests.ui.pages.LoginPage
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate

@Tag("mobile")
@DisplayName("Тест 5: заявка с телефона (Appium + Selenide)")
class MobileApplicationTest {

    @BeforeEach
    fun startPhone() = MobileDriver.start()

    @AfterEach
    fun stopPhone() = MobileDriver.stop()

    @Test
    @DisplayName("Клиент проходит калькулятор и форму, заявка уходит на рассмотрение")
    fun `client submits application from phone`() {
        val client = Db.createClient()

        LoginPage().open().loginAs(client.email, Db.CLIENT_PASSWORD)

        open("/microloan")
        elements("button").findBy(text("Оформить заявку")).click()

        element("#ml-last").setValue(client.lastName)
        element("#ml-first").setValue(client.firstName)
        element("#ml-phone").setValue(client.phone)
        element("#ml-income").setValue("2000")
        setReactInput("#ml-birth", LocalDate.now().minusYears(45).toString())
        element("form select").selectOptionByValue("FEMALE")
        element("#ml-country").setValue("BY")
        element("#ml-city").setValue(client.city)
        elements("button").findBy(text("Отправить заявку")).click()
        webdriver().shouldHave(urlContaining("/cabinet/applications"))
        element("body").shouldHave(text("На рассмотрении"))
        assertThat(Db.latestApplicationStatus(client.email)).isEqualTo("SUBMITTED")
    }

    /**
     * Поле type="date" в мобильном Chrome открывает системный календарь, setValue туда не печатает.
     * Ставим значение через JS так, чтобы React его заметил: родной setter + событие input.
     */
    private fun setReactInput(selector: String, value: String) {
        executeJavaScript<Any>(
            """
            const el = document.querySelector(arguments[0]);
            const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
            setter.call(el, arguments[1]);
            el.dispatchEvent(new Event('input', { bubbles: true }));
            """.trimIndent(),
            selector, value,
        )
    }
}