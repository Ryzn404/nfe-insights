package com.nfeinsights.invoice;

import com.nfeinsights.nfe.TaxAmounts;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Nota com itens. Quantidade e valor unitário seguem como texto para não perder casas decimais. */
public record InvoiceDetail(
        long id,
        String accessKey,
        int number,
        int series,
        OffsetDateTime issuedAt,
        LocalDate issueDate,
        String issuerDocument,
        String issuerName,
        String issuerUf,
        String recipientDocument,
        String recipientName,
        String recipientUf,
        long totalCents,
        TaxAmounts taxes,
        List<Item> items) {

    public record Item(
            int itemNumber,
            String productCode,
            String description,
            String ncm,
            String cfop,
            String unit,
            String quantity,
            String unitPrice,
            long totalCents,
            TaxAmounts taxes) {}

    static InvoiceDetail from(Invoice invoice) {
        List<Item> items = invoice.getItems().stream()
                .map(item -> new Item(
                        item.getItemNumber(),
                        item.getProductCode(),
                        item.getDescription(),
                        item.getNcm(),
                        item.getCfop(),
                        item.getUnit(),
                        item.getQuantity().toPlainString(),
                        item.getUnitPrice().toPlainString(),
                        item.getTotalCents(),
                        item.getTaxes()))
                .toList();
        return new InvoiceDetail(
                invoice.getId(),
                invoice.getAccessKey(),
                invoice.getNumber(),
                invoice.getSeries(),
                invoice.getIssuedAt(),
                invoice.getIssueDate(),
                invoice.getIssuerDocument(),
                invoice.getIssuerName(),
                invoice.getIssuerUf(),
                invoice.getRecipientDocument(),
                invoice.getRecipientName(),
                invoice.getRecipientUf(),
                invoice.getTotalCents(),
                invoice.getTaxes(),
                items);
    }
}
