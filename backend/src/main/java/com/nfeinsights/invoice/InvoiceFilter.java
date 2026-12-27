package com.nfeinsights.invoice;

import com.nfeinsights.nfe.Cnpj;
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

    /** CNPJ ou chave, com ou sem a pontuação que a tela usa: "12.ABC.345/01DE-35" ou a chave em grupos de 4. */
    private static final Pattern CODE = Pattern.compile("[0-9A-Za-z\\s./-]+");

    /** Tamanho da raiz do CNPJ. Um trecho menor só vale se não der para confundir com outra coisa. */
    private static final int CNPJ_ROOT = 8;

    /** Menor trecho que mistura letras e números, como "12AB". */
    private static final int MIN_MIXED = 4;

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
            params.put("issuer", document(issuerDocument));
        }
        String state = printable(uf, "");
        if (!state.isEmpty()) {
            conditions.add(alias + ".issuer_uf = :uf");
            params.put("uf", state.toUpperCase(Locale.ROOT));
        }
        String text = printable(query, " ");
        if (!text.isEmpty()) {
            String escaped = escapeLike(text.toLowerCase(Locale.ROOT));
            params.put("qText", "%" + withoutAccents(escaped).replace(' ', '%') + "%");
            StringBuilder search = new StringBuilder("(").append(searchable(alias + ".issuer_name"));
            Integer number = exactNumber(text);
            if (number != null) {
                search.append(" OR " + alias + ".invoice_number = :qNumber");
                params.put("qNumber", number);
            }
            String code = codeFragment(text);
            if (code != null) {
                search.append(" OR " + alias + ".issuer_document LIKE :qCode OR " + alias + ".access_key LIKE :qCode");
                params.put("qCode", "%" + code + "%");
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

    /** O documento como está no banco: sem pontuação e, se for um CNPJ com letras, em maiúsculas. */
    private static String document(String typed) {
        String code = typed.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
        return Cnpj.hasLayout(code) ? code : typed.replaceAll("\\D", "");
    }

    /**
     * O trecho de CNPJ ou de chave que o texto pode ser, como está no banco, ou nulo. Texto curto fica de fora: o "12" de
     * "1/2" casaria com quase toda chave, e "de" ou "luz", com as letras de um CNPJ qualquer.
     */
    private static String codeFragment(String text) {
        if (!CODE.matcher(text).matches()) {
            return null;
        }
        String code = text.replaceAll("[\\s./-]", "").toUpperCase(Locale.ROOT);
        boolean hasDigits = code.matches(".*\\d.*");
        boolean hasLetters = code.matches(".*[A-Z].*");
        int shortest = CNPJ_ROOT;
        if (hasDigits && hasLetters) {
            shortest = MIN_MIXED;
        } else if (hasDigits && code.equals(text)) {
            shortest = 1;
        }
        return code.length() < shortest ? null : code;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
