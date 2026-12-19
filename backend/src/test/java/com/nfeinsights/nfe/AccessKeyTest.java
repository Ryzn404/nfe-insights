package com.nfeinsights.nfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AccessKeyTest {

    // cUF 35, AAMM 2603, CNPJ 11222333000181, modelo 55, série 001, nNF 123, tpEmis 1, cNF 12345678
    private static final String BODY = "3526031122233300018155001000000123112345678";
    private static final String VALID = BODY + "1";

    @Test
    void checkDigitFollowsModulo11() {
        assertThat(AccessKey.checkDigit(BODY)).isEqualTo(1);
    }

    @Test
    void checkDigitIsZeroWhenRemainderIsZeroOrOne() {
        assertThat(AccessKey.checkDigit("3526031122233300018155001000000123100000007"))
                .isZero(); // resto 0
        assertThat(AccessKey.checkDigit("3526031122233300018155001000000123100000002"))
                .isZero(); // resto 1
    }

    @Test
    void parsesValidKeyAndExposesModel() {
        AccessKey key = AccessKey.parse(VALID);

        assertThat(key.value()).isEqualTo(VALID);
        assertThat(key.model()).isEqualTo("55");
    }

    @Test
    void acceptsNFePrefix() {
        assertThat(AccessKey.parse("NFe" + VALID).value()).isEqualTo(VALID);
    }

    @Test
    void rejectsWrongLength() {
        assertThatThrownBy(() -> AccessKey.parse("123"))
                .isInstanceOf(InvalidNfeException.class)
                .hasMessageContaining("44 dígitos");
    }

    @Test
    void rejectsNonDigits() {
        assertThatThrownBy(() -> AccessKey.parse(BODY.substring(0, 42) + "AB"))
                .isInstanceOf(InvalidNfeException.class)
                .hasMessageContaining("44 dígitos");
    }

    @Test
    void rejectsWrongCheckDigit() {
        assertThatThrownBy(() -> AccessKey.parse(BODY + "2"))
                .isInstanceOf(InvalidNfeException.class)
                .hasMessageContaining("dígito verificador");
    }
}
