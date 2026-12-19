package com.nfeinsights.invoice;

import com.nfeinsights.nfe.ParsedInvoice;
import com.nfeinsights.nfe.TaxAmounts;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** NF-e importada. A chave de acesso é única: é ela que identifica a nota e barra duplicatas. */
@Entity
@Table(name = "invoice")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "invoice_seq")
    @SequenceGenerator(name = "invoice_seq", allocationSize = 50)
    private Long id;

    private String accessKey;

    @Column(name = "invoice_number")
    private int number;

    private int series;
    private OffsetDateTime issuedAt;
    private LocalDate issueDate;
    private String issuerDocument;
    private String issuerName;
    private String issuerUf;
    private String recipientDocument;
    private String recipientName;
    private String recipientUf;
    private long totalCents;

    @Embedded
    private TaxAmounts taxes;

    private Instant importedAt;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("itemNumber")
    private List<InvoiceItem> items = new ArrayList<>();

    protected Invoice() {}

    public static Invoice from(ParsedInvoice parsed, Instant importedAt) {
        Invoice invoice = new Invoice();
        invoice.accessKey = parsed.accessKey();
        invoice.number = parsed.number();
        invoice.series = parsed.series();
        invoice.issuedAt = parsed.issuedAt();
        invoice.issueDate = parsed.issueDate();
        invoice.issuerDocument = parsed.issuer().document();
        invoice.issuerName = parsed.issuer().name();
        invoice.issuerUf = parsed.issuer().uf();
        if (parsed.recipient() != null) {
            invoice.recipientDocument = parsed.recipient().document();
            invoice.recipientName = parsed.recipient().name();
            invoice.recipientUf = parsed.recipient().uf();
        }
        invoice.totalCents = parsed.totalCents();
        invoice.taxes = parsed.taxes();
        invoice.importedAt = importedAt;
        parsed.items().forEach(item -> invoice.items.add(InvoiceItem.from(invoice, item)));
        return invoice;
    }

    public Long getId() {
        return id;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public int getNumber() {
        return number;
    }

    public int getSeries() {
        return series;
    }

    public OffsetDateTime getIssuedAt() {
        return issuedAt;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public String getIssuerDocument() {
        return issuerDocument;
    }

    public String getIssuerName() {
        return issuerName;
    }

    public String getIssuerUf() {
        return issuerUf;
    }

    public String getRecipientDocument() {
        return recipientDocument;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public String getRecipientUf() {
        return recipientUf;
    }

    public long getTotalCents() {
        return totalCents;
    }

    public TaxAmounts getTaxes() {
        return taxes;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public List<InvoiceItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
