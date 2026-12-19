package com.nfeinsights.nfe;

import java.util.regex.Pattern;

/**
 * Chave de acesso da NF-e: 44 dígitos, sendo o último o dígito verificador (módulo 11).
 *
 * <p>Composição: cUF(2) AAMM(4) CNPJ(14) modelo(2) série(3) número(9) tpEmis(1) cNF(8) DV(1).
 */
public final class AccessKey {

    private static final Pattern FORTY_FOUR_DIGITS = Pattern.compile("\\d{44}");

    private final String value;

    private AccessKey(String value) {
        this.value = value;
    }

    /** Aceita a chave pura ou com o prefixo "NFe" usado no atributo {@code Id} de {@code infNFe}. */
    public static AccessKey parse(String raw) {
        String digits = raw == null ? "" : raw.strip();
        if (digits.startsWith("NFe")) {
            digits = digits.substring(3);
        }
        if (!FORTY_FOUR_DIGITS.matcher(digits).matches()) {
            throw new InvalidNfeException("Chave de acesso deve ter 44 dígitos: " + raw);
        }
        int expected = checkDigit(digits.substring(0, 43));
        if (digits.charAt(43) - '0' != expected) {
            throw new InvalidNfeException(
                    "Chave de acesso inválida: dígito verificador não confere (esperado " + expected + ")");
        }
        return new AccessKey(digits);
    }

    /** Pesos de 2 a 9, da direita para a esquerda; resto 0 ou 1 resulta em DV 0. */
    public static int checkDigit(String first43Digits) {
        int sum = 0;
        int weight = 2;
        for (int i = first43Digits.length() - 1; i >= 0; i--) {
            sum += (first43Digits.charAt(i) - '0') * weight;
            weight = weight == 9 ? 2 : weight + 1;
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    public String value() {
        return value;
    }

    /** Modelo do documento (posições 21 e 22): "55" para NF-e, "65" para NFC-e. */
    public String model() {
        return value.substring(20, 22);
    }

    @Override
    public String toString() {
        return value;
    }
}
