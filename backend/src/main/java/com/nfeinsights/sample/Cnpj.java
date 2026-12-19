package com.nfeinsights.sample;

import java.util.regex.Pattern;

/** Dígitos verificadores de CNPJ (módulo 11), usados para gerar CNPJs fictícios porém válidos. */
public final class Cnpj {

    private static final int[] FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final Pattern TWELVE_DIGITS = Pattern.compile("\\d{12}");
    private static final Pattern FOURTEEN_DIGITS = Pattern.compile("\\d{14}");

    private Cnpj() {}

    public static String withCheckDigits(String base12) {
        if (!TWELVE_DIGITS.matcher(base12).matches()) {
            throw new IllegalArgumentException("Base do CNPJ deve ter 12 dígitos: " + base12);
        }
        int first = checkDigit(base12, FIRST_WEIGHTS);
        int second = checkDigit(base12 + first, SECOND_WEIGHTS);
        return base12 + first + second;
    }

    public static boolean isValid(String cnpj) {
        if (cnpj == null
                || !FOURTEEN_DIGITS.matcher(cnpj).matches()
                || cnpj.chars().distinct().count() == 1) {
            return false;
        }
        return withCheckDigits(cnpj.substring(0, 12)).equals(cnpj);
    }

    private static int checkDigit(String digits, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += (digits.charAt(i) - '0') * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }
}
