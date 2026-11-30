package dev.nosurprise.blacklist.check;

import java.util.List;
import java.util.UUID;

/**
 * Результат проверки. entryIds — какие записи совпали (для аудита у вызывающего). Причины внесения наружу
 * не отдаём: потребителю нужен только факт, а причина — для админа (§4).
 */
public record CheckResponse(boolean blacklisted, List<UUID> entryIds) {
}
