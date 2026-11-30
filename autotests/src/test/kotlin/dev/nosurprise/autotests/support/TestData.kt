package dev.nosurprise.autotests.support
import java.util.UUID
import kotlin.random.Random
/*
 * Генераторы тестовых данных. Пригодятся на шаге 4: каждый тест создаёт СВОЕГО клиента
 * с уникальной почтой и телефоном, чтобы тесты не мешали друг другу.
 *
 * Твоя задача на шаге 1 — заменить каждый TODO(...) рабочим кодом, пока FirstTest не станет зелёным.
 * TODO("текст") в Kotlin — это функция, которая бросает NotImplementedError. Пока она на месте, тест красный.
 */

/** Данные клиента для тестов. `data class` сам генерирует equals, toString и copy. */
data class TestClient(
    val email: String,
    val phone: String,
    val lastName: String = "Тестова",
    val firstName: String = "Анна",
    val sex: String = "FEMALE",
    val city: String = "Минск",
)

/**
 * Случайный белорусский номер: "+37529" и ещё 7 цифр, например "+375291234567".
 * Подсказка: kotlin.random.Random.nextInt(0, 10_000_000) и String.padStart(7, '0').
 */
fun randomPhone(): String {
    val n = Random.nextInt(0, 10_000_000)
    val digits = n.toString().padStart(7, '0')
    return "+37529$digits"
}

/**
 * Уникальная почта: "autotest-<что-то уникальное>@test.local".
 * Подсказка: java.util.UUID.randomUUID() или System.currentTimeMillis(). Строковый шаблон: "a-$x@b".
 */
fun uniqueEmail(): String {
    val n = UUID.randomUUID()
    return "autotest-$n@test.local"
}

/**
 * Подпись класса скоринга, как бейдж в админке: null -> "нет", иначе сам класс ("B1", "F").
 * Подсказка: в Kotlin `String?` — строка, которая может быть null. Пригодится оператор ?:
 */
fun ratingLabel(ratingClass: String?): String {
    return ratingClass ?: "нет"
}
