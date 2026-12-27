package com.nfeinsights.nfe;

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

    /** Exemplo do manual da Receita Federal: 12.ABC.345/01DE-35. */
    @Test
    void lettersFollowTheOfficialExample() {
        assertThat(Cnpj.withCheckDigits("12ABC34501DE")).isEqualTo("12ABC34501DE35");
        assertThat(Cnpj.isValid("12ABC34501DE35")).isTrue();
    }

    /** Valores calculados à parte com a rotina do Anexo I da Nota Técnica Conjunta 2025.001. */
    @Test
    void lettersAreAcceptedAnywhereBeforeTheCheckDigits() {
        for (String cnpj : new String[] {"309572840B7K55", "ABCDEFGH000195", "ZZZZZZZZZZZZ62", "00000000000A04"}) {
            assertThat(Cnpj.isValid(cnpj)).as(cnpj).isTrue();
        }
    }

    @Test
    void lowercaseAndMisplacedLettersAreInvalid() {
        for (String cnpj :
                new String[] {"12abc34501de35", "12ABC34501DE3A", "12ABC34501DE36", "12ABC34501D35", "12ÁBC34501DE35"
                }) {
            assertThat(Cnpj.isValid(cnpj)).as(cnpj).isFalse();
        }
        assertThat(Cnpj.isValid(null)).isFalse();
    }
}
