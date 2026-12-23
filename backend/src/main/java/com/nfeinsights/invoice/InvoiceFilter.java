package com.nfeinsights.invoice;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Filtro único compartilhado pelo painel, pela lista de notas e pela exportação. Campos nulos ou em branco são
 * ignorados.
 */
public record InvoiceFilter(LocalDate from, LocalDate to, String issuerDocument, String uf, String query) {

    public static final InvoiceFilter NONE = new InvoiceFilter(null, null, null, null, null);

    /** Dígitos com a pontuação que a tela usa: "11.222.333/0001-81" ou a chave em grupos de 4. */
    private static final Pattern FORMATTED_DIGITS = Pattern.compile("[\\d\\s./-]+");

    /** Menor trecho formatado que vale a pena comparar só pelos dígitos: a raiz do CNPJ. */
    private static final int MIN_FORMATTED_DIGITS = 8;

    private static final String ACCENTED = "áàâãäéèêëíìîïóòôõöúùûüçñÁÀÂÃÄÉÈÊËÍÌÎÏÓÒÔÕÖÚÙÛÜÇÑ";
    private static final String PLAIN = "aaaaaeeeeiiiiooooouuuucnaaaaaeeeeiiiiooooouuuucn";

    /** Monta o WHERE para a tabela {@code invoice} com o apelido informado. SQL portável (H2 e PostgreSQL). */
    public SqlWhere where(String alias) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        if (from != null) {
            conditions.add(alias + ".issue_date >= :from");
            params.put("from", from);
        }
        if (to != null) {
            conditions.add(alias + ".issue_date <= :to");
            params.put("to", to);
        }
        if (hasText(issuerDocument)) {
            conditions.add(alias + ".issuer_document = :issuer");
            params.put("issuer", issuerDocument.replaceAll("\\D", ""));
        }
        String state = printable(uf, "");
        if (!state.isEmpty()) {
            conditions.add(alias + ".issuer_uf = :uf");
            params.put("uf", state.toUpperCase(Locale.ROOT));
        }
        String text = printable(query, " ");
        if (!text.isEmpty()) {
            String escaped = escapeLike(text.toLowerCase(Locale.ROOT));
            params.put("qLike", "%" + escaped + "%");
            params.put("qText", "%" + withoutAccents(escaped).replace(' ', '%') + "%");
            StringBuilder search = new StringBuilder("(")
                    .append(searchable(alias + ".issuer_name"))
                    .append(" OR " + alias + ".issuer_document LIKE :qLike ESCAPE '\\'")
                    .append(" OR " + alias + ".access_key LIKE :qLike ESCAPE '\\'");
            Integer number = exactNumber(text);
            if (number != null) {
                search.append(" OR " + alias + ".invoice_number = :qNumber");
                params.put("qNumber", number);
            }
            String digits = formattedDigits(text);
            if (digits != null) {
                search.append(
                        " OR " + alias + ".issuer_document LIKE :qDigits OR " + alias + ".access_key LIKE :qDigits");
                params.put("qDigits", "%" + digits + "%");
            }
            search.append(" OR EXISTS (SELECT 1 FROM invoice_item qi WHERE qi.invoice_id = " + alias + ".id" + " AND "
                    + searchable("qi.description") + ")");
            search.append(")");
            conditions.add(search.toString());
        }
        String clause = conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions);
        return new SqlWhere(clause, params);
    }

    /** Compara sem acento nem caixa. O espaço da busca vale qualquer trecho: descrições têm espaços duplos. */
    private static String searchable(String column) {
        return "TRANSLATE(LOWER(" + column + "), '" + ACCENTED + "', '" + PLAIN + "') LIKE :qText ESCAPE '\\'";
    }

    private static String withoutAccents(String text) {
        StringBuilder plain = new StringBuilder(text);
        for (int i = 0; i < plain.length(); i++) {
            int accent = ACCENTED.indexOf(plain.charAt(i));
            if (accent >= 0) {
                plain.setCharAt(i, PLAIN.charAt(accent));
            }
        }
        return plain.toString();
    }

    /** Texto do usuário sem espaços repetidos nem caracteres de controle: o PostgreSQL recusa o NUL. */
    private static String printable(String value, String separator) {
        return value == null
                ? ""
                : value.replaceAll("[\\p{Cc}\\s\u00a0]+", separator).strip();
    }

    /** Escapa {@code \}, {@code %} e {@code _} para que o texto do usuário seja literal num LIKE. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static Integer exactNumber(String text) {
        if (!text.matches("\\d{1,9}")) {
            return null;
        }
        return Integer.valueOf(text);
    }

    /** Um texto curto como "1/2" fica de fora: a chave tem 44 dígitos e "12" casaria com quase todas as notas. */
    private static String formattedDigits(String text) {
        if (!FORMATTED_DIGITS.matcher(text).matches()) {
            return null;
        }
        String digits = text.replaceAll("\\D", "");
        return digits.length() < MIN_FORMATTED_DIGITS || digits.equals(text) ? null : digits;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
