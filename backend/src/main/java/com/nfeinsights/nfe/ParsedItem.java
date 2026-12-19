package com.nfeinsights.nfe;

import java.math.BigDecimal;

/** Item ({@code det}) da NF-e. Quantidade e valor unitário mantêm as casas decimais do XML. */
public record ParsedItem(
        int number,
        String productCode,
        String description,
        String ncm,
        String cfop,
        String unit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        long totalCents,
        TaxAmounts taxes) {}
