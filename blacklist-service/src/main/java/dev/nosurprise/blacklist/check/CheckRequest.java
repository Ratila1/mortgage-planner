package dev.nosurprise.blacklist.check;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Кого проверить (BLACKLIST.md §4). Все поля необязательны: проверяем по тому, что есть. Совпадение — по телефону
 * или по фамилии + имени + дате рождения (отчество — если указано в записи).
 */
public record CheckRequest(@Size(max = 20) String phone,
                           @Size(max = 100) String lastName,
                           @Size(max = 100) String firstName,
                           @Size(max = 100) String middleName,
                           LocalDate birthDate) {
}
