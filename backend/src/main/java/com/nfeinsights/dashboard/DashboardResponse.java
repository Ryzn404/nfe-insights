package com.nfeinsights.dashboard;

import com.nfeinsights.nfe.TaxAmounts;
import java.util.List;
import java.util.UUID;

/** {@code runningImportId} é a importação em andamento, se houver: até ela acabar, os números são parciais. */
public record DashboardResponse(
        UUID runningImportId,
        Summary summary,
        List<MonthlyTotal> monthly,
        List<SupplierTotal> topSuppliers,
        List<ProductTotal> topProducts,
        List<NcmTotal> topNcm,
        List<CfopTotal> cfops) {

    /** {@code taxCents} soma ICMS, ST, IPI, PIS e COFINS; {@code taxBurdenBasisPoints} é taxCents/totalCents. */
    public record Summary(
            long invoiceCount,
            long supplierCount,
            long totalCents,
            TaxAmounts taxes,
            long taxCents,
            long taxBurdenBasisPoints) {}

    public record MonthlyTotal(String month, long totalCents, long invoiceCount) {}

    public record SupplierTotal(String document, String name, String uf, long totalCents, long invoiceCount) {}

    public record ProductTotal(String description, String ncm, long totalCents, long itemCount) {}

    public record NcmTotal(String ncm, String sampleDescription, long totalCents, long itemCount) {}

    public record CfopTotal(String cfop, String description, long totalCents, long itemCount) {}
}
