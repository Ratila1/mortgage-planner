package dev.nosurprise.autotests.ui.pages

import com.codeborne.selenide.Condition.visible
import com.codeborne.selenide.Selenide.`$x`
import com.codeborne.selenide.Selenide.open

/**
 * Уведомления (`/notifications`).
 *
 * <p>Для заявки, подписанной при подаче, бэк присылает одно уведомление — `LOAN_ISSUED`
 * уже после активации займа: «одобрена» клиенту не нужно, он подписал договор в форме.
 */
class NotificationsPage {

    fun open(): NotificationsPage {
        open("/notifications")
        return this
    }

    /** Карточка «Заём выдан»: договор подписан при подаче, PDF доступен кнопкой. */
    fun shouldShowIssuedLoan(): NotificationsPage {
        `$x`("//p[normalize-space()='Заём выдан']").shouldBe(visible)
        `$x`("//p[contains(., 'Договор подписан при подаче заявки')]").shouldBe(visible)
        `$x`("//button[contains(normalize-space(), 'Скачать договор (PDF)')]").shouldBe(visible)
        return this
    }
}
