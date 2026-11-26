package dev.nosurprise.autotests.support

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import okhttp3.MultipartBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Контракт mortgage-planner backend — только то, что нужно для сидинга и админской части UI-теста (T4):
 * пользователь с подтверждённой почтой, профиль с телефоном, KYC и одобрение заявки.
 *
 * <p>Заявку создаёт браузер (телефон подтверждается кодом из SMS прямо в форме), поэтому POST
 * /api/loans/applications здесь нет: тест только читает свою заявку и одобряет её от админа.
 *
 * <p>Тела — обычные [JsonObject]: Gson сериализует их как JSON, а тесту не нужны типизированные DTO
 * чужого контракта (сравните с SmsApi: там DTO есть, потому что проверяется контракт SMS-сервиса).
 */
interface BackendApi {

    @POST("/api/auth/register")
    fun register(@Body body: JsonObject): Call<Void>

    @POST("/api/auth/login")
    fun login(@Body body: JsonObject): Call<JsonObject>

    @PUT("/api/me/profile")
    fun saveProfile(
        @Header("Authorization") authorization: String,
        @Body body: JsonObject,
    ): Call<JsonObject>

    @Multipart
    @POST("/api/me/kyc/passport")
    fun uploadPassport(
        @Header("Authorization") authorization: String,
        @Part file: MultipartBody.Part,
    ): Call<JsonObject>

    /** PageResponse { items, total, page, size }: заявки клиента, свежие первыми. */
    @GET("/api/loans/applications")
    fun myApplications(
        @Header("Authorization") authorization: String,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): Call<JsonObject>

    @GET("/api/loans/applications/{id}")
    fun application(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    ): Call<JsonObject>

    @GET("/api/notifications")
    fun notifications(@Header("Authorization") authorization: String): Call<JsonArray>

    @GET("/api/admin/loan-applications/{id}")
    fun adminApplication(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    ): Call<JsonObject>

    @POST("/api/admin/loan-applications/{id}/approve")
    fun approve(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body body: JsonObject,
    ): Call<JsonObject>
}
