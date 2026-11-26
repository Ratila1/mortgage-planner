package dev.nosurprise.autotests.ui.pages

import com.codeborne.selenide.Condition.enabled
import com.codeborne.selenide.Condition.visible
import com.codeborne.selenide.Selenide.`$x`
import com.codeborne.selenide.Selenide.open

/**
 * Калькулятор микрозайма (`/microloan`).
 *
 * <p>Форма подачи (`/microloan/application`) получает параметры займа через state навигации,
 * поэтому прямая ссылка на неё редиректит обратно: заявка подаётся только из калькулятора.
 * Тип, сумма и срок при открытии уже выставлены в допустимые значения (первый активный тип,
 * его минимальная сумма и середина срока) — заполнять параметры вручную не нужно.
 */
class MicroloanCalculatorPage {

    fun open(): MicroloanCalculatorPage {
        open("/microloan")
        return this
    }

    fun startApplication(): MicroloanCalculatorPage {
        `$x`("//button[normalize-space()='Оформить заявку']").shouldBe(visible, enabled).click()
        return this
    }
}
