package dev.nosurprise.common.clock;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class ClockUtilsTest {

    @Test
    void nowReturnsUtcInstant() {
        Instant before = Instant.now();
        Instant now = ClockUtils.now();
        Instant after = Instant.now();

        assertThat(now).isAfterOrEqualTo(before);
        assertThat(now).isBeforeOrEqualTo(after);
    }

    @Test
    void zoneIsUtc() {
        assertThat(ClockUtils.zone()).isEqualTo(ZoneId.of("UTC"));
    }
}
