package com.nfeinsights.nfe;

import java.util.regex.Pattern;

/**
 * Chave de acesso da NF-e: 44 posições, sendo a última o dígito verificador ({@link CheckDigit}).
 *
 * <p>Composição: cUF(2) AAMM(4) CNPJ(14) modelo(2) série(3) número(9) tpEmis(1) cNF(8) DV(1). Só o CNPJ pode ter
 * letras, e não nos dígitos verificadores dele.
 */
public final class AccessKey {

    private static final int LENGTH = 44;

    /** Expressão da Nota Técnica Conjunta 2025.001 (item 5). */
    private static final Pattern LAYOUT = Pattern.compile("[0-9]{6}[A-Z0-9]{12}[0-9]{26}");

    private final String value;

    private AccessKey(String value) {
        this.value = value;
    }

    /** Aceita a chave pura ou com o prefixo "NFe" usado no atributo {@code Id} de {@code infNFe}. */
    public static AccessKey parse(String raw) {
        String key = raw == null ? "" : raw.strip();
        if (key.startsWith("NFe")) {
            key = key.substring(3);
        }
        if (key.length() != LENGTH) {
            throw new InvalidNfeException("Chave de acesso deve ter 44 posições: " + raw);
        }
        if (!LAYOUT.matcher(key).matches()) {
            throw new InvalidNfeException(
                    "Chave de acesso inválida: só o CNPJ (posições 7 a 18) aceita letras, sempre maiúsculas: " + key);
        }
        int expected = checkDigit(key.substring(0, 43));
        if (key.charAt(43) - '0' != expected) {
            throw new InvalidNfeException(
                    "Chave de acesso inválida: dígito verificador não confere (esperado " + expected + ")");
        }
        return new AccessKey(key);
    }

    public static int checkDigit(String first43) {
        return CheckDigit.of(first43);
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
