package dev.nosurprise.autotests.api

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import dev.nosurprise.autotests.config.Config
import io.qameta.allure.okhttp3.AllureOkHttp3
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.jackson.JacksonConverterFactory

/**
 * Собирает Retrofit: OkHttp (ходит по сети) + Jackson (JSON <-> data class).
 * Любой тест получает готовый клиент так: ApiClient.create(BlacklistApi::class.java)
 */
object ApiClient {

    private val mapper = jacksonObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)   // лишние поля в ответе не страшны

    private val http = OkHttpClient.Builder()
        .addInterceptor(AllureOkHttp3())   // перехватчик: каждый запрос и ответ уходит в отчёт Allure
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl(Config.baseUrl + "/")      // у Retrofit baseUrl обязан заканчиваться на "/"
        .client(http)
        .addConverterFactory(JacksonConverterFactory.create(mapper))
        .build()

    /** Из интерфейса с аннотациями делает рабочий объект: вызываешь его методы — уходят HTTP-запросы. */
    fun <T> create(api: Class<T>): T = retrofit.create(api)

    /**
     * Поле `code` из тела ошибки (RFC 7807): {"status":403,"code":"FORBIDDEN",...}.
     * Нужно тестам, которые проверяют ошибки. Для успешного ответа вернёт null.
     */
    fun errorCode(response: Response<*>): String? =
        response.errorBody()?.string()?.let { mapper.readTree(it).get("code")?.asText() }
}
