package dev.nosurprise.autotests.mobile

import com.codeborne.selenide.Configuration
import com.codeborne.selenide.Selenide
import com.codeborne.selenide.WebDriverRunner
import dev.nosurprise.autotests.config.Config
import io.appium.java_client.android.AndroidDriver
import io.appium.java_client.android.options.UiAutomator2Options
import java.net.URI

/** Chrome на Android-эмуляторе через Appium. Дальше Selenide работает с ним как с обычным браузером. */
object MobileDriver {

    fun start() {
        val options = UiAutomator2Options()
            .withBrowserName("Chrome")
        options.setCapability("appium:chromedriverAutodownload", true)
        options.setCapability("goog:chromeOptions", mapOf("args" to listOf("--disable-fre", "--no-first-run")))

        val driver = AndroidDriver(URI(Config.appiumUrl).toURL(), options)
        WebDriverRunner.setWebDriver(driver)
        Configuration.baseUrl = Config.emulatorBaseUrl
    }

    fun stop() = Selenide.closeWebDriver()
}