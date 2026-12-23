package com.nfeinsights.invoice;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class InvoiceFilterTest {

    @Test
    void emptyFilterHasNoWhere() {
        SqlWhere where = InvoiceFilter.NONE.where("i");

        assertThat(where.clause()).isEmpty();
        assertThat(where.params()).isEmpty();
    }

    @Test
    void whereCombinesAllFilters() {
        InvoiceFilter filter = new InvoiceFilter(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), "11.222.333/0001-81", "sp", "Papel 123");

        SqlWhere where = filter.where("i");

        assertThat(where.clause())
                .startsWith("WHERE i.issue_date >= :from AND i.issue_date <= :to")
                .contains("i.issuer_document = :issuer", "i.issuer_uf = :uf")
                .contains("(LOWER(i.issuer_name), ", "LIKE :qText ESCAPE '\\'")
                .contains("i.access_key LIKE :qLike ESCAPE '\\'")
                .contains("EXISTS (SELECT 1 FROM invoice_item qi WHERE qi.invoice_id = i.id")
                .doesNotContain(":qNumber");
        assertThat(where.params())
                .containsEntry("from", LocalDate.of(2026, 1, 1))
                .containsEntry("to", LocalDate.of(2026, 3, 31))
                .containsEntry("issuer", "11222333000181")
                .containsEntry("uf", "SP")
                .containsEntry("qLike", "%papel 123%")
                .containsEntry("qText", "%papel%123%");
    }

    @Test
    void digitsOnlyQueryAlsoMatchesExactNumber() {
        SqlWhere where = new InvoiceFilter(null, null, null, null, "4521").where("n");

        assertThat(where.clause()).contains("n.invoice_number = :qNumber");
        assertThat(where.params()).containsEntry("qNumber", 4521);
    }

    @Test
    void blankValuesAreIgnored() {
        assertThat(new InvoiceFilter(null, null, " ", "", "  ").where("i").clause())
                .isEmpty();
    }

    @Test
    void escapesLikeWildcards() {
        SqlWhere where = new InvoiceFilter(null, null, null, null, "50%_Off\\").where("i");

        assertThat(where.params()).containsEntry("qLike", "%50\\%\\_off\\\\%");
    }

    @Test
    void onlyLongFormattedNumbersAreComparedByDigits() {
        assertThat(new InvoiceFilter(null, null, null, null, "11.222.333")
                        .where("i")
                        .params())
                .containsEntry("qDigits", "%11222333%");
        assertThat(new InvoiceFilter(null, null, null, null, "1/2").where("i").params())
                .as("\"12\" casaria com a chave de quase todas as notas")
                .doesNotContainKey("qDigits");
    }

    @Test
    void textSearchIgnoresAccentsCaseAndExtraSpaces() {
        SqlWhere where = new InvoiceFilter(null, null, null, null, "  LÂMPADA \u00a0 Led ").where("i");

        assertThat(where.params()).containsEntry("qText", "%lampada%led%");
    }

    @Test
    void controlCharactersNeverReachTheDatabase() {
        assertThat(new InvoiceFilter(null, null, null, "S\0P", "a\0b")
                        .where("i")
                        .params())
                .as("o PostgreSQL recusa o caractere NUL")
                .containsEntry("uf", "SP")
                .containsEntry("qText", "%a%b%")
                .containsEntry("qLike", "%a b%");
        assertThat(new InvoiceFilter(null, null, null, "\0", "\0").where("i").clause())
                .isEmpty();
    }
}
