package dev.nosurprise.autotests.api

import dev.nosurprise.autotests.api.dto.LoginRequest
import dev.nosurprise.autotests.api.dto.LoginResponse
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Интерфейс = описание эндпоинтов. Реализации нет: её генерирует Retrofit.
 * Читается так: «POST на api/auth/login, тело — LoginRequest, в ответе — LoginResponse».
 */
interface AuthApi {

    @POST("api/auth/login")
    fun login(@Body request: LoginRequest): Call<LoginResponse>
}
