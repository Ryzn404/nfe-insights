package com.nfeinsights.invoice;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Filtro único compartilhado pelo painel, pela lista de notas e pela exportação. Campos nulos ou em branco são
 * ignorados.
 */
public record InvoiceFilter(LocalDate from, LocalDate to, String issuerDocument, String uf, String query) {

    public static final InvoiceFilter NONE = new InvoiceFilter(null, null, null, null, null);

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
        if (hasText(uf)) {
            conditions.add(alias + ".issuer_uf = :uf");
            params.put("uf", uf.trim().toUpperCase(Locale.ROOT));
        }
        if (hasText(query)) {
            String text = query.trim();
            params.put("qLike", "%" + escapeLike(text.toLowerCase(Locale.ROOT)) + "%");
            StringBuilder search = new StringBuilder("(")
                    .append("LOWER(" + alias + ".issuer_name) LIKE :qLike ESCAPE '\\'")
                    .append(" OR " + alias + ".issuer_document LIKE :qLike ESCAPE '\\'")
                    .append(" OR " + alias + ".access_key LIKE :qLike ESCAPE '\\'");
            Integer number = exactNumber(text);
            if (number != null) {
                search.append(" OR " + alias + ".invoice_number = :qNumber");
                params.put("qNumber", number);
            }
            search.append(" OR EXISTS (SELECT 1 FROM invoice_item qi WHERE qi.invoice_id = " + alias + ".id"
                    + " AND LOWER(qi.description) LIKE :qLike ESCAPE '\\')");
            search.append(")");
            conditions.add(search.toString());
        }
        String clause = conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions);
        return new SqlWhere(clause, params);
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

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
