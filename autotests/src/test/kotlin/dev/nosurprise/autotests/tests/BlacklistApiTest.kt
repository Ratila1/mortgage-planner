package dev.nosurprise.autotests.tests

import dev.nosurprise.autotests.api.ApiClient
import dev.nosurprise.autotests.api.BlacklistApi
import dev.nosurprise.autotests.api.dto.AddBlacklistRequest
import dev.nosurprise.autotests.db.Db
import dev.nosurprise.autotests.support.Steps
import dev.nosurprise.autotests.support.randomPhone
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Тест 1 из плана: админ ведёт чёрный список через API.
 * Реальные запросы идут в поднятый docker compose, поэтому перед запуском: docker compose up -d.
 */
@DisplayName("Тест 1: чёрный список (API)")
class BlacklistApiTest {

    private val blacklistApi = ApiClient.create(BlacklistApi::class.java)

    @Test
    @DisplayName("Админ вносит запись и видит её, и убирает")
    fun `admin adds finds and removes entry`(){
        val admin = Steps.loginAdmin()
        val phone = randomPhone()

        val added = blacklistApi.add(admin, AddBlacklistRequest(phone, "Захотел")).execute()
        assertThat(added.code()).isEqualTo(201)

        val entry = added.body()!!
        assertThat(entry.active).isTrue()
        assertThat(entry.phone).isEqualTo(phone)

        val found = blacklistApi.getBlacklist(admin, phone).execute()
        assertThat(found.code()).isEqualTo(200)
        assertThat(found.body()!!.items.map { it.id }).containsExactly(entry.id)

        val removed = blacklistApi.remove(admin, entry.id).execute()
        assertThat(removed.code()).isEqualTo(200)
        assertThat(removed.body()!!.active).isFalse()
        assertThat(removed.body()!!.removedAt).isNotNull()

        val afterRemove = blacklistApi.getBlacklist(admin, phone).execute()
        assertThat(afterRemove.body()!!.items).isEmpty()

    }

    @Test
    @DisplayName("Обычный клиент не может вносить в чёрный список — 403")
    fun `regular user is forbidden`() {
        val client = Db.createClient()
        val token = Steps.login(client.email, Db.CLIENT_PASSWORD)

        val response = blacklistApi.add(token, AddBlacklistRequest(randomPhone(), "попытка клиента")).execute()

        assertThat(response.code()).isEqualTo(403)
        assertThat(ApiClient.errorCode(response)).isEqualTo("FORBIDDEN")
    }

    @Test
    @DisplayName("Без токена — 401")
    fun `request without token is rejected`() {
        val response = blacklistApi.add(null, AddBlacklistRequest(randomPhone(), "без токена")).execute()

        assertThat(response.code()).isEqualTo(401)
        assertThat(ApiClient.errorCode(response)).isEqualTo("UNAUTHORIZED")
    }

}
