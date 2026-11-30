package dev.nosurprise.autotests.api

import dev.nosurprise.autotests.api.dto.ApplicationResponse
import dev.nosurprise.autotests.api.dto.SubmitApplicationRequest
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface LoanApi {

    @POST("api/loans/applications")
    fun submit(
        @Header("Authorization") auth: String,
        @Body request: SubmitApplicationRequest,
    ): Call<ApplicationResponse>

}