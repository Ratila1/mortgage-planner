package dev.nosurprise.autotests.stubs

import com.github.tomakehurst.wiremock.client.WireMock
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.serverError
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import dev.nosurprise.autotests.config.Config
import io.qameta.allure.Step
import java.net.URI
import java.util.UUID

/** Управление WireMock, который стоит вместо blacklist-service (docker-compose.autotests.yml). */
object BlacklistStub {

    private const val PATH = "/blacklist/internal/v1/checks"

    private val wm: WireMock = URI(Config.wiremockUrl).let { WireMock(it.host, it.port) }

    @Step("Заглушка: {phone} в чёрном списке")
    fun blacklisted(phone: String) {
        wm.register(
            post(urlEqualTo(PATH))
                .withRequestBody(matchingJsonPath("$.phone", equalTo(phone)))
                .atPriority(1)
                .willReturn(okJson("""{"blacklisted":true,"entryIds":["${UUID.randomUUID()}"]}"""))
        )
    }

    @Step("Заглушка: для {phone} сервис отвечает 500")
    fun fails(phone: String) {
        wm.register(
            post(urlEqualTo(PATH))
                .withRequestBody(matchingJsonPath("$.phone", equalTo(phone)))
                .atPriority(1)
                .willReturn(serverError())
        )
    }

    /** Сколько раз credit-policy спросил про этот телефон. */
    fun callsFor(phone: String): Int =
        wm.find(
            postRequestedFor(urlEqualTo(PATH))
                .withRequestBody(matchingJsonPath("$.phone", equalTo(phone)))
        ).size

    /** Убрать заглушки тестов, оставить ответ по умолчанию из mappings/. */
    fun reset() = wm.resetToDefaultMappings()
}