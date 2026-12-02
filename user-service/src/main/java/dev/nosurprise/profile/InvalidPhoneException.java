package dev.nosurprise.profile;

/**
 * Телефон из формы прошёл только регулярку {@code ^\+?\d{10,15}$}: он может быть не каноническим
 * (например, с ведущим нулём в национальной части). Бот Telegram и SMS-сервис сравнивают номер
 * с E.164, поэтому хранение «как ввели» приводит к промаху lookup. 400 VALIDATION_FAILED.
 */
public class InvalidPhoneException extends RuntimeException {

    public InvalidPhoneException(String phone) {
        super("Invalid phone number: " + phone);
    }
}