package dev.nosurprise.autotests.api

import dev.nosurprise.autotests.api.dto.AddBlacklistRequest
import dev.nosurprise.autotests.api.dto.BlacklistEntry
import dev.nosurprise.autotests.api.dto.BlacklistPage
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Админский API чёрного списка: nginx отдаёт его по /blacklist/...
 * `auth: String?` — значение заголовка Authorization ("Bearer <токен>"). Если передать null,
 * Retrofit заголовок просто не отправит: так проверяем запрос без токена.
 */
interface BlacklistApi {

    // Образец: добавить запись.
    @POST("blacklist/api/admin/blacklist")
    fun add(
        @Header("Authorization") auth: String?,
        @Body request: AddBlacklistRequest,
    ): Call<BlacklistEntry>

    @GET("blacklist/api/admin/blacklist")
    fun getBlacklist(
        @Header("Authorization") auth: String?,
        @Query("query") query: String,
    ): Call<BlacklistPage>

    @DELETE("blacklist/api/admin/blacklist/{id}")
    fun remove(
        @Header("Authorization") auth: String?,
        @Path("id") id: String,
    ): Call<BlacklistEntry>
}
