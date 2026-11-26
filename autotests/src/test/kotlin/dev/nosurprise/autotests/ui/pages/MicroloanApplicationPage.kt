package dev.nosurprise.autotests.ui.pages

import com.codeborne.selenide.Condition.disabled
import com.codeborne.selenide.Condition.enabled
import com.codeborne.selenide.Condition.value
import com.codeborne.selenide.Condition.visible
import com.codeborne.selenide.Selenide.`$`
import com.codeborne.selenide.Selenide.`$x`
import dev.nosurprise.autotests.support.MobileKeyboard

/**
 * Форма подачи заявки (`/microloan/application`).
 *
 * <p>С текущего фронта телефон подтверждается кодом из SMS ДО отправки: верный код сразу отправляет
 * заявку (второй кнопки нет), поэтому форма и есть место проверки SMS-панели. Данные профиля приходят
 * из `/api/me/profile` и уже заполнены — тест их не переписывает.
 *
 * <p>Кнопки под полями: на Android мягкая клавиатура перекрывает их, поэтому перед кликом она убирается.
 */
class MicroloanApplicationPage {

    fun shouldBePrefilled(phone: String): MicroloanApplicationPage {
        `$`("#ml-last").shouldBe(visible)
        `$`("#ml-phone").shouldHave(value(phone))
        return this
    }

    fun requestCode(): MicroloanApplicationPage {
        MobileKeyboard.hideIfAndroid()
        `$x`("//button[normalize-space()='Подтвердить телефон']").shouldBe(visible, enabled).click()
        return this
    }

    /** 202 от бэка: подсказка про SMS и кнопка в обратном отсчёте 60 с (недоступна до конца кулдауна). */
    fun shouldShowCodeSent(): MicroloanApplicationPage {
        `$x`("//p[contains(., 'Код отправлен. Введите цифры из SMS')]").shouldBe(visible)
        `$x`("//button[contains(normalize-space(), 'Подтвердить телефон (')]").shouldBe(visible, disabled)
        return this
    }

    fun enterCode(code: String): MicroloanApplicationPage {
        `$`("input[placeholder='Код из SMS']").shouldBe(visible).setValue(code)
        return this
    }

    fun confirmAndSubmit(): MicroloanApplicationPage {
        MobileKeyboard.hideIfAndroid()
        `$x`("//button[normalize-space()='Подтвердить и отправить']").shouldBe(visible, enabled).click()
        return this
    }

    /**
     * Верный код отправляет заявку и уводит в «Мои заявки» (SPA-навигация, без перезагрузки).
     * Ждём через Selenide, а не Awaitility: драйвер привязан к потоку теста.
     */
    fun shouldBeSubmitted() {
        `$x`("//h1[contains(normalize-space(), 'Мои заявки на микрозайм')]").shouldBe(visible)
    }
}
