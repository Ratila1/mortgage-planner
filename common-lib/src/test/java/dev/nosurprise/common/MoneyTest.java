package dev.nosurprise.common;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MoneyTest {

    @Test
    void roundHalfUpToTwoDecimals() {
        assertThat(Money.round(new BigDecimal("1.234"))).isEqualByComparingTo("1.23");
        assertThat(Money.round(new BigDecimal("1.235"))).isEqualByComparingTo("1.24");
        assertThat(Money.round(new BigDecimal("1.236"))).isEqualByComparingTo("1.24");
        assertThat(Money.round(new BigDecimal("1.005"))).isEqualByComparingTo("1.01");
    }

    @Test
    void scaleIsAlwaysTwo() {
        assertThat(Money.round(new BigDecimal("5")).scale()).isEqualTo(Money.SCALE);
        assertThat(Money.round(new BigDecimal("0.1")).scale()).isEqualTo(Money.SCALE);
        assertThat(Money.round(new BigDecimal("123.4567")).scale()).isEqualTo(Money.SCALE);
    }

    @Test
    void roundingModeIsHalfUp() {
        assertThat(Money.ROUNDING).isEqualByComparingTo(java.math.RoundingMode.HALF_UP);
        assertThat(Money.SCALE).isEqualTo(2);
    }
}
