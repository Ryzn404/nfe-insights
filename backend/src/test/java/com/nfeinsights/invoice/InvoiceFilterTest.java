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
                .contains("i.issuer_document LIKE :qCode OR i.access_key LIKE :qCode")
                .contains("EXISTS (SELECT 1 FROM invoice_item qi WHERE qi.invoice_id = i.id")
                .doesNotContain(":qNumber");
        assertThat(where.params())
                .containsEntry("from", LocalDate.of(2026, 1, 1))
                .containsEntry("to", LocalDate.of(2026, 3, 31))
                .containsEntry("issuer", "11222333000181")
                .containsEntry("uf", "SP")
                .containsEntry("qCode", "%PAPEL123%")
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

        assertThat(where.params()).containsEntry("qText", "%50\\%\\_off\\\\%");
    }

    @Test
    void whatCanBePartOfACnpjOrKeyIsComparedWithoutPunctuationAndInUppercase() {
        assertThat(code("4521")).isEqualTo("%4521%");
        assertThat(code("11.222.333")).isEqualTo("%11222333%");
        assertThat(code("12.abc.345/01de-35")).isEqualTo("%12ABC34501DE35%");
        assertThat(code("3526 1212 ABC3")).isEqualTo("%35261212ABC3%");
        assertThat(code("12.AB")).isEqualTo("%12AB%");
        assertThat(code("AB.CDE.FGH")).as("raiz só com letras").isEqualTo("%ABCDEFGH%");
    }

    @Test
    void shortOrCommonTextIsNotComparedWithCnpjAndKey() {
        for (String text : new String[] {"1/2", "11.222", "luz", "de", "S.A.", "a/c", "M-8", "-", "lâmpada", "50%"}) {
            assertThat(code(text)).as(text).isNull();
        }
    }

    @Test
    void issuerFilterAcceptsTheCnpjAsShownOnScreen() {
        assertThat(issuer("12.abc.345/01de-35")).isEqualTo("12ABC34501DE35");
        assertThat(issuer("123.456.789-01")).isEqualTo("12345678901");
        assertThat(issuer("abc")).isEmpty();
    }

    private static Object code(String query) {
        return new InvoiceFilter(null, null, null, null, query)
                .where("i")
                .params()
                .get("qCode");
    }

    private static String issuer(String document) {
        return (String) new InvoiceFilter(null, null, document, null, null)
                .where("i")
                .params()
                .get("issuer");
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
                .containsEntry("qText", "%a%b%");
        assertThat(new InvoiceFilter(null, null, null, "\0", "\0").where("i").clause())
                .isEmpty();
    }
}
