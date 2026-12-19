package com.nfeinsights.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nfeinsights.nfe.NfeParser;
import com.nfeinsights.nfe.ParsedInvoice;
import com.nfeinsights.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class InvoiceRepositoryTest extends IntegrationTest {

    private static final Instant IMPORTED_AT = Instant.parse("2026-03-16T12:00:00Z");

    @Autowired
    private InvoiceRepository invoices;

    @Autowired
    private NfeParser parser;

    @Test
    void savesInvoiceWithItemsAndFindsByKey() {
        ParsedInvoice parsed = parse("nfeproc-lucro-real.xml");

        Invoice saved = invoices.save(Invoice.from(parsed, IMPORTED_AT));

        assertThat(invoices.existsByAccessKey(parsed.accessKey())).isTrue();
        Invoice loaded = invoices.findWithItemsById(saved.getId()).orElseThrow();
        assertThat(loaded.getIssueDate()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(loaded.getIssuedAt()).isAtSameInstantAs(parsed.issuedAt());
        assertThat(loaded.getIssuerName()).isEqualTo("Distribuidora Exemplo de Papéis Ltda");
        assertThat(loaded.getRecipientDocument()).isEqualTo("58290133000120");
        assertThat(loaded.getTotalCents()).isEqualTo(286681);
        assertThat(loaded.getTaxes()).isEqualTo(parsed.taxes());
        assertThat(loaded.getItems())
                .extracting(InvoiceItem::getItemNumber, InvoiceItem::getNcm)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "48025610"),
                        org.assertj.core.groups.Tuple.tuple(2, "84439933"),
                        org.assertj.core.groups.Tuple.tuple(3, "84721000"));
        assertThat(loaded.getItems().get(2).getUnitPrice()).isEqualByComparingTo("45.3333333333");
        assertThat(loaded.getItems().get(1).getTaxes())
                .isEqualTo(parsed.items().get(1).taxes());
    }

    @Test
    void savesInvoiceWithoutRecipient() {
        Invoice saved = invoices.save(Invoice.from(parse("nfe-sem-proc-simples.xml"), IMPORTED_AT));

        assertThat(invoices.findWithItemsById(saved.getId()).orElseThrow().getRecipientName())
                .isNull();
    }

    @Test
    void duplicateAccessKeyViolatesUniqueConstraint() {
        ParsedInvoice parsed = parse("nfeproc-lucro-real.xml");
        invoices.saveAndFlush(Invoice.from(parsed, IMPORTED_AT));

        assertThatThrownBy(() -> invoices.saveAndFlush(Invoice.from(parsed, IMPORTED_AT)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private ParsedInvoice parse(String fixture) {
        return parser.parse(new ByteArrayInputStream(fixtureBytes(fixture)));
    }
}
