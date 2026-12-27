package com.nfeinsights.nfe;

import java.util.regex.Pattern;

/**
 * CNPJ: 12 posições com números ou letras maiúsculas (raiz e ordem do estabelecimento) e 2 dígitos verificadores. As
 * letras existem desde julho de 2026 (IN RFB 2.229/2024) e podem ser qualquer uma das 26; quem já tinha número continua
 * com ele.
 */
public final class Cnpj {

    /** Expressão da Nota Técnica Conjunta 2025.001 (item 4) para todo campo de CNPJ dos documentos fiscais. */
    private static final Pattern LAYOUT = Pattern.compile("[A-Z0-9]{12}[0-9]{2}");

    private static final Pattern BASE = Pattern.compile("[A-Z0-9]{12}");
    private static final String ZEROS = "0".repeat(14);

    private Cnpj() {}

    public static String withCheckDigits(String base12) {
        if (!BASE.matcher(base12).matches()) {
            throw new IllegalArgumentException("Base do CNPJ deve ter 12 números ou letras maiúsculas: " + base12);
        }
        String first = base12 + CheckDigit.of(base12);
        return first + CheckDigit.of(first);
    }

    /** Tem o formato de um CNPJ, sem conferir os dígitos verificadores. */
    public static boolean hasLayout(String text) {
        return LAYOUT.matcher(text).matches();
    }

    public static boolean isValid(String cnpj) {
        return cnpj != null && problem(cnpj) == null;
    }

    /** O que há de errado com o CNPJ, para mostrar a quem importou a nota, ou nulo se ele é válido. */
    static String problem(String cnpj) {
        if (!hasLayout(cnpj)) {
            return "são 12 números ou letras maiúsculas e mais 2 dígitos";
        }
        if (cnpj.equals(ZEROS)) {
            return "só tem zeros";
        }
        String expected = withCheckDigits(cnpj.substring(0, 12)).substring(12);
        return cnpj.endsWith(expected) ? null : "dígito verificador não confere: esperado " + expected;
    }
}
