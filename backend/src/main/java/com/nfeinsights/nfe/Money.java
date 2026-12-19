package com.nfeinsights.nfe;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Conversões de valores monetários do XML (ponto decimal, até 2 casas) para centavos inteiros. */
public final class Money {

    private Money() {}

    /**
     * Converte "1234.56" em 123456. Zeros à direita são aceitos ("10.500"); casas significativas além da
     * segunda lançam {@link ArithmeticException}, porque arredondar esconderia um XML fora do layout.
     */
    public static long toCents(String decimal) {
        return new BigDecimal(decimal.strip())
                .setScale(2, RoundingMode.UNNECESSARY)
                .unscaledValue()
                .longValueExact();
    }
}
