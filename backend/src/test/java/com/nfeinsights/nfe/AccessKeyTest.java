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
                .hasMessage("Chave de acesso deve ter 44 posições: 123");
    }

    /** Dígitos calculados à parte com a rotina do Anexo II da Nota Técnica Conjunta 2025.001. */
    @Test
    void lettersOfTheCnpjCountInTheCheckDigit() {
        for (String key : new String[] {
            "35261212ABC34501DE35550010000001231123456781",
            "35260312ABC34501DE35550010000001231123456782",
            "352603ZZZZZZZZZZZZ62550010000001231123456784"
        }) {
            assertThat(AccessKey.parse("NFe" + key).value()).isEqualTo(key);
            assertThat(AccessKey.parse(key).model()).isEqualTo("55");
        }
        assertThatThrownBy(() -> AccessKey.parse("35261212ABC34501DE35550010000001231123456782"))
                .hasMessage("Chave de acesso inválida: dígito verificador não confere (esperado 1)");
    }

    @Test
    void rejectsLettersOutsideTheCnpjAndLowercase() {
        for (String key : new String[] {
            BODY.substring(0, 42) + "AB", // no fim
            "A5261212ABC34501DE35550010000001231123456781", // na UF
            "35261212ABC34501DEA5550010000001231123456781", // no dígito do CNPJ
            "35261212abc34501de35550010000001231123456781"
        }) {
            assertThatThrownBy(() -> AccessKey.parse(key))
                    .isInstanceOf(InvalidNfeException.class)
                    .hasMessage("Chave de acesso inválida: só o CNPJ (posições 7 a 18) aceita letras,"
                            + " sempre maiúsculas: " + key);
        }
    }

    @Test
    void rejectsWrongCheckDigit() {
        assertThatThrownBy(() -> AccessKey.parse(BODY + "2"))
                .isInstanceOf(InvalidNfeException.class)
                .hasMessageContaining("dígito verificador");
    }
}
