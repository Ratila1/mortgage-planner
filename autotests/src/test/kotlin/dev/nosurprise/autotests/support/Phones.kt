package dev.nosurprise.autotests.support

import java.util.concurrent.ThreadLocalRandom

object Phones {

    /**
     * Код оператора и допустимые первые цифры абонентской части: life:) 25 — только 5/6/7/9,
     * A1 29 — без 0, МТС 33 и A1 44 — любые, 17 — городской Минск. Ограничения взяты из плана
     * нумерации libphonenumber, по которому sms-verification-service валидирует номер (иначе 422).
     */
    private val PREFIXES = listOf(
        "17" to "0123456789",
        "25" to "5679",
        "29" to "123456789",
        "33" to "0123456789",
        "44" to "0123456789",
    )

    /**
     * Валидный белорусский номер +375 (код) XXXXXXX; код оператора и первые цифры выбираются
     * случайно, чтобы тесты не залипали на одном префиксе. Уникален на каждый тест-метод:
     * лимит сервиса считается на номер (3/мин), иначе соседний кейс получал бы 429.
     */
    fun unique(): String {
        val random = ThreadLocalRandom.current()
        val (code, firstDigits) = PREFIXES[random.nextInt(PREFIXES.size)]
        val first = firstDigits[random.nextInt(firstDigits.length)]
        val rest = "%06d".format(random.nextInt(1_000_000))
        return "+375$code$first$rest"
    }
}
