package com.nfeinsights.nfe;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

/** Conversões de valores monetários do XML (ponto decimal, até 2 casas) para centavos inteiros. */
public final class Money {

    /**
     * O layout da NF-e usa até 13 dígitos inteiros, sem sinal nem expoente. A checagem vem antes do BigDecimal
     * porque "1E+100000000" cabe em poucos bytes e ocuparia a CPU por minutos ao virar centavos.
     */
    private static final Pattern AMOUNT = Pattern.compile("\\d{1,13}(\\.\\d{1,10})?");

    private Money() {}

    /**
     * Converte "1234.56" em 123456. Zeros à direita são aceitos ("10.500"); casas significativas além da segunda lançam
     * {@link ArithmeticException}, porque arredondar esconderia um XML fora do layout. Texto que não é um valor do
     * layout lança {@link NumberFormatException}.
     */
    public static long toCents(String decimal) {
        String value = decimal.strip();
        if (!AMOUNT.matcher(value).matches()) {
            throw new NumberFormatException("Valor fora do layout da NF-e");
        }
        return new BigDecimal(value)
                .setScale(2, RoundingMode.UNNECESSARY)
                .unscaledValue()
                .longValueExact();
    }
}
