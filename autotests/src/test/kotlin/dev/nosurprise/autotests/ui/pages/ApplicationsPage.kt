package dev.nosurprise.autotests.ui.pages

import com.codeborne.selenide.Condition.visible
import com.codeborne.selenide.Selenide.`$x`
import com.codeborne.selenide.Selenide.open

/**
 * «Мои заявки» (`/cabinet/applications`): таблица заявок со статусом и, для выданного займа,
 * датой возврата и кнопкой скачивания договора. Сюда форма подачи уводит после верного кода.
 */
class ApplicationsPage {

    fun open(): ApplicationsPage {
        open("/cabinet/applications")
        return this
    }

    /**
     * ACTIVE = «Заём выдан»: договор подписан при подаче, отдельный шаг подписи не нужен.
     * Дата возврата появляется вместе с активацией; сам PDF в списке не отдаётся
     * (`documents` приходит только в карточке заявки), поэтому кнопки скачивания здесь нет.
     */
    fun shouldShowIssuedLoan(): ApplicationsPage {
        `$x`("//span[normalize-space()='Заём выдан']").shouldBe(visible)
        `$x`("//p[contains(., 'Вернуть до')]").shouldBe(visible)
        return this
    }
}
