package dev.nosurprise.common.clock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/**
 * Единая точка получения текущего времени UTC (§9 INSTRUCTION.md).
 * В сервисах инжектится Spring-бин {@link java.time.Clock}; этот класс даёт
 * статический доступ для纯 Java-кода (например, калькулятор, утилиты)
 * без необходимости тащить Spring в common-lib.
 * <p>
 * Всегда UTC, без летнего времени.
 */
public final class ClockUtils {

    private static final java.time.Clock SYSTEM_UTC = java.time.Clock.systemUTC();

    private ClockUtils() {
    }

    /** Текущий момент времени в UTC. */
    public static Instant now() {
        return SYSTEM_UTC.instant();
    }

    /** Часовой пояс UTC. */
    public static ZoneId zone() {
        return ZoneId.of("UTC");
    }
}
