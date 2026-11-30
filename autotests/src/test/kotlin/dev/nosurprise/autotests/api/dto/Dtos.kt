package dev.nosurprise.autotests.api.dto

import java.math.BigDecimal

/*
 * Формы JSON, как их отдаёт и принимает наш API. Поля называются так же, как в JSON.
 * Лишние поля в ответе Jackson игнорирует (см. ApiClient), так что здесь только то, что нужно тестам.
 * `String?` — поле может быть null (например, у снятой записи removedAt заполнен, у активной — null).
 */

data class LoginRequest(val email: String, val password: String)

data class LoginResponse(val accessToken: String)

data class AddBlacklistRequest(val phone: String, val reason: String)

data class BlacklistEntry(
    val id: String,
    val phone: String?,
    val reason: String,
    val addedBy: String,
    val active: Boolean,
    val removedAt: String?,
)

/** Ответ поиска: items — найденные записи, total — сколько всего. */
data class BlacklistPage(val items: List<BlacklistEntry>, val total: Long)

data class ProfileRequest(val lastName: String,
    val firstName: String,
    val middleName: String?,
    val phone: String,
    val monthlyIncome: BigDecimal,
    val birthDate: String,
    val sex: String,
    val country: String,
    val city: String,)

data class SubmitApplicationRequest(
    val loanTypeId: String,
    val amount: BigDecimal,
    val termDays: Int,
    val profile: ProfileRequest,
)

data class ApplicationResponse(val id: String, val status: String)