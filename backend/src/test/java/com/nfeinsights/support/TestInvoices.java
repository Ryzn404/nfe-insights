package com.nfeinsights.support;

import com.nfeinsights.invoice.Invoice;
import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.nfe.ParsedInvoice;
import com.nfeinsights.nfe.ParsedItem;
import com.nfeinsights.nfe.Party;
import com.nfeinsights.nfe.TaxAmounts;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Monta notas com valores escolhidos pelo teste e as salva, para conferir agregações com números exatos. */
public final class TestInvoices {

    private static final AtomicLong SEQUENCE = new AtomicLong(1);

    private TestInvoices() {}

    public static Builder invoice() {
        return new Builder();
    }

    public static final class Builder {
        private String accessKey = String.format("%044d", SEQUENCE.getAndIncrement());
        private int number = 1;
        private String issuerDocument = "11222333000181";
        private String issuerName = "Fornecedor Teste Ltda";
        private String issuerUf = "SP";
        private LocalDate date = LocalDate.of(2026, 1, 15);
        private Long totalCents;
        private TaxAmounts taxes = TaxAmounts.ZERO;
        private final List<ParsedItem> items = new ArrayList<>();

        public Builder accessKey(String value) {
            accessKey = value;
            return this;
        }

        public Builder number(int value) {
            number = value;
            return this;
        }

        public Builder issuer(String document, String name, String uf) {
            issuerDocument = document;
            issuerName = name;
            issuerUf = uf;
            return this;
        }

        public Builder date(LocalDate value) {
            date = value;
            return this;
        }

        public Builder total(long cents) {
            totalCents = cents;
            return this;
        }

        public Builder taxes(long icms, long icmsSt, long ipi, long pis, long cofins, long approximate) {
            taxes = new TaxAmounts(icms, icmsSt, ipi, pis, cofins, approximate);
            return this;
        }

        /** Item de quantidade 1; o total da nota, se não informado, é a soma dos itens. */
        public Builder item(String description, String ncm, String cfop, long totalCents) {
            int itemNumber = items.size() + 1;
            items.add(new ParsedItem(
                    itemNumber,
                    "P" + itemNumber,
                    description,
                    ncm,
                    cfop,
                    "UN",
                    new BigDecimal("1.0000"),
                    BigDecimal.valueOf(totalCents, 2),
                    totalCents,
                    TaxAmounts.ZERO));
            return this;
        }

        public ParsedInvoice build() {
            long total = totalCents != null
                    ? totalCents
                    : items.stream().mapToLong(ParsedItem::totalCents).sum();
            return new ParsedInvoice(
                    accessKey,
                    number,
                    1,
                    date.atTime(10, 0).atOffset(ZoneOffset.ofHours(-3)),
                    date,
                    new Party(issuerDocument, issuerName, issuerUf),
                    new Party("58290133000120", "Comprador Teste", "SP"),
                    total,
                    taxes,
                    List.copyOf(items));
        }

        public Invoice save(InvoiceRepository repository) {
            return repository.save(Invoice.from(build(), Instant.parse("2026-12-19T12:00:00Z")));
        }
    }
}
