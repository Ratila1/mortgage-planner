package dev.nosurprise.common.problem;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Утилита RFC 7807 ProblemDetail без Spring (§9 INSTRUCTION.md).
 * Собирает {@code Map} для сериализации в {@code application/problem+json}:
 * type, title, status, detail и дополнительные свойства (в т. ч. {@code code}).
 * Сервисы сами решают, как сериализовать эту карту (Jackson ObjectMapper и т. п.).
 */
public final class ProblemJson {

    private ProblemJson() {
    }

    /**
     * Собирает тело ProblemDetail.
     *
     * @param status HTTP-статус
     * @param title  краткое описание (reason phrase)
     * @param detail человекопонятное описание ошибки
     * @param properties дополнительные свойства верхнего уровня (например, {@code code})
     * @body-ready карта для Jackson-сериализации
     */
    public static Map<String, Object> build(int status, String title, String detail,
                                            Map<String, ?> properties) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", title);
        body.put("status", status);
        body.put("detail", detail);
        if (properties != null) {
            body.putAll(properties);
        }
        return body;
    }

    /**
     * Удобный метод для ответа с полем {@code code}.
     */
    public static Map<String, Object> withCode(int status, String title, String detail,
                                               String code) {
        return build(status, title, detail, Map.of("code", code));
    }
}
