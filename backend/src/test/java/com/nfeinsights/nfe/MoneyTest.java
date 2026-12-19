package com.nfeinsights.nfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void toCentsHandlesScales() {
        assertThat(Money.toCents("0")).isZero();
        assertThat(Money.toCents("10")).isEqualTo(1000);
        assertThat(Money.toCents("10.5")).isEqualTo(1050);
        assertThat(Money.toCents("0.10")).isEqualTo(10);
        assertThat(Money.toCents("1234.56")).isEqualTo(123456);
        assertThat(Money.toCents("10.500")).isEqualTo(1050);
        assertThat(Money.toCents("9999999999999.99")).isEqualTo(999999999999999L);
    }

    @Test
    void toCentsRejectsThreeSignificantDecimals() {
        assertThatThrownBy(() -> Money.toCents("1.234")).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void toCentsRejectsGarbage() {
        assertThatThrownBy(() -> Money.toCents("12,50")).isInstanceOf(NumberFormatException.class);
    }
}
