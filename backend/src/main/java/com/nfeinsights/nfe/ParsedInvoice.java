package com.nfeinsights.nfe;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Dados extraídos de uma NF-e 4.00. {@code issueDate} é a data local do emitente (o fuso que está no próprio
 * dhEmi), usada para filtros e agrupamento por mês. {@code recipient} pode ser nulo.
 */
public record ParsedInvoice(
        String accessKey,
        int number,
        int series,
        OffsetDateTime issuedAt,
        LocalDate issueDate,
        Party issuer,
        Party recipient,
        long totalCents,
        TaxAmounts taxes,
        List<ParsedItem> items) {}
