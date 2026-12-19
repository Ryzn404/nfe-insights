package com.nfeinsights.nfe;

import jakarta.persistence.Embeddable;

/**
 * Impostos destacados na NF-e, em centavos. {@code approximateTaxesCents} é o vTotTrib (Lei 12.741/2012), uma
 * estimativa informativa que não entra na carga tributária calculada.
 */
@Embeddable
public record TaxAmounts(
        long icmsCents, long icmsStCents, long ipiCents, long pisCents, long cofinsCents, long approximateTaxesCents) {

    public static final TaxAmounts ZERO = new TaxAmounts(0, 0, 0, 0, 0, 0);

    /** ICMS + ICMS-ST + IPI + PIS + COFINS: a base da carga tributária. */
    public long sumWithoutApproximate() {
        return icmsCents + icmsStCents + ipiCents + pisCents + cofinsCents;
    }

    public TaxAmounts plus(TaxAmounts other) {
        return new TaxAmounts(
                icmsCents + other.icmsCents,
                icmsStCents + other.icmsStCents,
                ipiCents + other.ipiCents,
                pisCents + other.pisCents,
                cofinsCents + other.cofinsCents,
                approximateTaxesCents + other.approximateTaxesCents);
    }
}
