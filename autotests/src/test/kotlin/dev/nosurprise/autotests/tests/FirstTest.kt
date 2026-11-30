package dev.nosurprise.autotests.tests

import dev.nosurprise.autotests.support.TestClient
import dev.nosurprise.autotests.support.randomPhone
import dev.nosurprise.autotests.support.ratingLabel
import dev.nosurprise.autotests.support.uniqueEmail
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Шаг 1: разминка. Систему не трогаем — учимся запускать тесты и читать результат.
 *
 * Как читать: класс = набор тестов, каждый метод с @Test = отдельный тест.
 * Имя в обратных кавычках `так` — Kotlin разрешает пробелы в имени функции, удобно для тестов.
 * @DisplayName — человеческое имя, которое увидишь в IntelliJ и потом в Allure.
 */
@DisplayName("Шаг 1: разминка")
class FirstTest {

    // Этот тест уже рабочий: запусти его первым и убедись, что всё собирается.
    @Test
    @DisplayName("JUnit находит тест, AssertJ проверяет результат")
    fun `two plus two is four`() {
        val sum = 2 + 2               // Arrange + Act
        assertThat(sum).isEqualTo(4)  // Assert
    }

    // Красный, пока randomPhone() — TODO. Тест написан, твоя задача — функция в TestData.kt.
    @Test
    @DisplayName("Телефон в формате +37529XXXXXXX и каждый раз новый")
    fun `random phone has belarus format`() {
        val first = randomPhone()
        val second = randomPhone()

        assertThat(first).matches("""\+37529\d{7}""")   // тройные кавычки: строка без экранирования
        assertThat(first).isNotEqualTo(second)
    }

    // Красный, пока uniqueEmail() — TODO.
    @Test
    @DisplayName("copy() меняет одно поле и оставляет остальные")
    fun `data class copy keeps other fields`() {
        val client = TestClient(email = uniqueEmail(), phone = "+375291111111")

        val sameButOtherPhone = client.copy(phone = "+375292222222")

        assertThat(client.email).startsWith("autotest-").endsWith("@test.local")
        assertThat(sameButOtherPhone.phone).isEqualTo("+375292222222")
        assertThat(sameButOtherPhone.email).isEqualTo(client.email)
        assertThat(sameButOtherPhone.city).isEqualTo("Минск")
    }

    // TODO(ты): этот тест напиши сам целиком.
    //  1. Добавь аннотации @Test и @DisplayName("...") — по образцу выше.
    //  2. Проверь две вещи: ratingLabel(null) равно "нет", ratingLabel("B1") равно "B1".
    //  3. Сначала запусти и посмотри, как он падает на TODO, потом реализуй ratingLabel.
    @Test
    @DisplayName("Чек скоринга, подпись скоринга")
    fun `rating label shows dash for missing scoring`() {
        val v1 = ratingLabel(null)
        val v2 = ratingLabel("B1")

        assertThat(v1).isEqualTo("нет")
        assertThat(v2).isEqualTo("B1")
    }
}
