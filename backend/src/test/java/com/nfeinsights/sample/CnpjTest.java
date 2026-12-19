package com.nfeinsights.sample;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CnpjTest {

    @Test
    void knownCnpjValidates() {
        assertThat(Cnpj.isValid("11222333000181")).isTrue();
        assertThat(Cnpj.withCheckDigits("112223330001")).isEqualTo("11222333000181");
    }

    @Test
    void wrongCheckDigitsAreInvalid() {
        assertThat(Cnpj.isValid("11222333000182")).isFalse();
        assertThat(Cnpj.isValid("1122233300018")).isFalse();
        assertThat(Cnpj.isValid("00000000000000")).isFalse();
    }

    @Test
    void generatedCnpjsAreValid() {
        for (String base : new String[] {"347651200001", "582901330001", "193847560001", "000000010001"}) {
            assertThat(Cnpj.isValid(Cnpj.withCheckDigits(base))).as(base).isTrue();
        }
    }
}
