package com.nfeinsights.invoice;

import com.nfeinsights.nfe.ParsedItem;
import com.nfeinsights.nfe.TaxAmounts;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "invoice_item")
public class InvoiceItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "invoice_item_seq")
    @SequenceGenerator(name = "invoice_item_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;

    private int itemNumber;
    private String productCode;
    private String description;
    private String ncm;
    private String cfop;
    private String unit;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private long totalCents;

    @Embedded
    private TaxAmounts taxes;

    protected InvoiceItem() {}

    static InvoiceItem from(Invoice invoice, ParsedItem parsed) {
        InvoiceItem item = new InvoiceItem();
        item.invoice = invoice;
        item.itemNumber = parsed.number();
        item.productCode = parsed.productCode();
        item.description = parsed.description();
        item.ncm = parsed.ncm();
        item.cfop = parsed.cfop();
        item.unit = parsed.unit();
        item.quantity = parsed.quantity();
        item.unitPrice = parsed.unitPrice();
        item.totalCents = parsed.totalCents();
        item.taxes = parsed.taxes();
        return item;
    }

    public Long getId() {
        return id;
    }

    public int getItemNumber() {
        return itemNumber;
    }

    public String getProductCode() {
        return productCode;
    }

    public String getDescription() {
        return description;
    }

    public String getNcm() {
        return ncm;
    }

    public String getCfop() {
        return cfop;
    }

    public String getUnit() {
        return unit;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public long getTotalCents() {
        return totalCents;
    }

    public TaxAmounts getTaxes() {
        return taxes;
    }
}
