package com.nfeinsights.invoice;

import java.time.LocalDate;

public record InvoiceSummary(
        long id,
        String accessKey,
        int number,
        int series,
        LocalDate issueDate,
        String issuerDocument,
        String issuerName,
        String issuerUf,
        long itemCount,
        long totalCents) {}
