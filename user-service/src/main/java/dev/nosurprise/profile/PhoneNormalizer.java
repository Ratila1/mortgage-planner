package dev.nosurprise.profile;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber;
import org.springframework.stereotype.Component;

/**
 * Приводит телефон к каноническому E.164 ({@code +375291234567}) до сохранения в профиль.
 * Регион по умолчанию не задан: сервис принимает только международный формат с {@code +}.
 * Хранение в E.164 гарантирует, что поиск по номеру (Telegram-бот, SMS) не промахнётся из-за
 * расхождения в записи одного и того же номера.
 */
@Component
public class PhoneNormalizer {

    private final PhoneNumberUtil util = PhoneNumberUtil.getInstance();

    public String toE164(String raw) {
        try {
            Phonenumber.PhoneNumber parsed = util.parse(raw, null);
            if (!util.isValidNumber(parsed)) {
                throw new InvalidPhoneException(raw);
            }
            return util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException e) {
            throw new InvalidPhoneException(raw);
        }
    }
}