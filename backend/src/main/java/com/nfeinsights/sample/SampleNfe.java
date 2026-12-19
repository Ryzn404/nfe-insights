package com.nfeinsights.sample;

import com.nfeinsights.nfe.TaxAmounts;
import com.nfeinsights.sample.SampleCatalog.Company;
import com.nfeinsights.sample.SampleCatalog.Product;
import java.time.OffsetDateTime;
import java.util.List;

/** NF-e fictícia já calculada: tudo o que o {@link NfeXmlWriter} precisa para escrever o XML. */
record SampleNfe(
        String accessKey,
        String randomCode,
        int number,
        int series,
        OffsetDateTime issuedAt,
        Company issuer,
        int crt,
        Company recipient,
        List<Item> items,
        TaxAmounts taxes,
        long totalCents,
        boolean reportsApproximateTaxes) {

    enum IcmsSituation {
        /** Tributado integralmente. */
        CST_00,
        /** Tributado e com ICMS-ST cobrado pelo fornecedor (substituto). */
        CST_10,
        /** ST já retido anteriormente: nada destacado na nota. */
        CST_60,
        /** Simples Nacional sem permissão de crédito. */
        CSOSN_102
    }

    record Item(
            int number,
            Product product,
            String cfop,
            int quantity,
            long unitPriceCents,
            long totalCents,
            IcmsSituation icmsSituation,
            int icmsBasisPoints,
            long icmsCents,
            int mvaBasisPoints,
            long stBaseCents,
            int stBasisPoints,
            long icmsStCents,
            int ipiBasisPoints,
            long ipiCents,
            int pisBasisPoints,
            long pisCents,
            int cofinsBasisPoints,
            long cofinsCents,
            long approximateTaxesCents) {

        TaxAmounts taxes() {
            return new TaxAmounts(icmsCents, icmsStCents, ipiCents, pisCents, cofinsCents, approximateTaxesCents);
        }

        long icmsBaseCents() {
            return icmsSituation == IcmsSituation.CST_00 || icmsSituation == IcmsSituation.CST_10 ? totalCents : 0;
        }
    }

    long productsCents() {
        return items.stream().mapToLong(Item::totalCents).sum();
    }
}
