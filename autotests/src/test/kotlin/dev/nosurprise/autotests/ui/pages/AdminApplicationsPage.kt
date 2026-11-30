package dev.nosurprise.autotests.ui.pages

import com.codeborne.selenide.CollectionCondition.size
import com.codeborne.selenide.Condition.exactText
import com.codeborne.selenide.Condition.text
import com.codeborne.selenide.Selenide.element
import com.codeborne.selenide.Selenide.elements
import com.codeborne.selenide.Selenide.open
import com.codeborne.selenide.SelenideElement
import io.qameta.allure.Step

class AdminApplicationsPage {

    @Step("Открыть админку → «Заявки микрозаймов»")
    fun open(): AdminApplicationsPage {
        open("/admin")
        elements("button").findBy(exactText("Заявки микрозаймов")).click()
        return this
    }

    @Step("Найти заявку по {query}")
    fun findSingleRow(query: String): SelenideElement{
        element("input[placeholder^='Поиск по ФИО']").setValue(query)
        elements("tbody tr").shouldHave(size(1))
        return elements("tbody tr").first()
    }

    fun approveButton(row: SelenideElement): SelenideElement =
        row.findAll("button").findBy(text("Одобрить"))

    @Step("Раскрыть карточку заявки")
    fun openCard(row: SelenideElement): SelenideElement {
        row.findAll("button").findBy(text("Подробнее")).click()
        return elements("section").findBy(text("Скорбалл"))   // секция «Скоринг» в карточке
    }


}