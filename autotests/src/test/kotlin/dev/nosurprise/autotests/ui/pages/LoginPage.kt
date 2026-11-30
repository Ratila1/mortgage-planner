package dev.nosurprise.autotests.ui.pages

import com.codeborne.selenide.Condition.disappear
import com.codeborne.selenide.Selenide.element
import com.codeborne.selenide.Selenide.open
import io.qameta.allure.Step

class LoginPage {

    @Step("Открыть страницу входа")
    fun open(): LoginPage{
        open("/login")
        return this
    }

    @Step("Войти {email}")
    fun loginAs(email: String, password: String){
        element("#email").setValue(email)
        element("#password").setValue(password)
        element("form button[type=submit]").click()
        element("#email").should(disappear)
    }

}