package com.nfeinsights.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.nfeinsights.dashboard.DashboardResponse.CfopTotal;
import com.nfeinsights.dashboard.DashboardResponse.MonthlyTotal;
import com.nfeinsights.dashboard.DashboardResponse.Summary;
import com.nfeinsights.dashboard.DashboardResponse.SupplierTotal;
import com.nfeinsights.invoice.InvoiceFilter;
import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.nfe.TaxAmounts;
import com.nfeinsights.support.IntegrationTest;
import com.nfeinsights.support.TestInvoices;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DashboardQueriesTest extends IntegrationTest {

    static final String ALFA = "11222333000181";
    static final String BETA = "58290133000120";

    @Autowired
    private DashboardQueries queries;

    @Autowired
    private InvoiceRepository invoices;

    /** Três notas: Alfa/SP em janeiro (2), Beta/MG em março. Total 175000; impostos 52375 (29,93%). */
    private void threeKnownInvoices() {
        TestInvoices.invoice()
                .issuer(ALFA, "Alfa Papéis", "SP")
                .date(LocalDate.of(2026, 1, 10))
                .taxes(18000, 2000, 5000, 1650, 7600, 20000)
                .item("Papel A4", "48025610", "5102", 60000)
                .item("Toner", "84439933", "5405", 40000)
                .save(invoices);
        TestInvoices.invoice()
                .issuer(ALFA, "Alfa Papéis", "SP")
                .date(LocalDate.of(2026, 1, 20))
                .taxes(9000, 0, 0, 825, 3800, 0)
                .item("Papel A4", "48025610", "5102", 50000)
                .save(invoices);
        TestInvoices.invoice()
                .issuer(BETA, "Beta Canetas", "MG")
                .date(LocalDate.of(2026, 3, 5))
                .taxes(4500, 0, 0, 0, 0, 0)
                .item("Caneta", "96081000", "6102", 25000)
                .save(invoices);
    }

    @Test
    void summarySumsTotalsAndTaxBurden() {
        threeKnownInvoices();

        Summary summary = queries.summary(InvoiceFilter.NONE);

        assertThat(summary.invoiceCount()).isEqualTo(3);
        assertThat(summary.supplierCount()).isEqualTo(2);
        assertThat(summary.totalCents()).isEqualTo(175000);
        assertThat(summary.taxes()).isEqualTo(new TaxAmounts(31500, 2000, 5000, 2475, 11400, 20000));
        assertThat(summary.taxCents()).isEqualTo(52375);
        // 52375 / 175000 = 29,9286% -> 2993 pontos-base (HALF_UP)
        assertThat(summary.taxBurdenBasisPoints()).isEqualTo(2993);
    }

    @Test
    void basisPointsRoundHalfUp() {
        assertThat(DashboardQueries.basisPoints(1, 8)).isEqualTo(1250);
        assertThat(DashboardQueries.basisPoints(1, 16000)).isEqualTo(1); // 0,625 -> 1
        assertThat(DashboardQueries.basisPoints(5, 0)).isZero();
    }

    @Test
    void monthlyFillsGaps() {
        threeKnownInvoices();

        assertThat(queries.monthly(InvoiceFilter.NONE))
                .containsExactly(
                        new MonthlyTotal("2026-01", 150000, 2),
                        new MonthlyTotal("2026-02", 0, 0),
                        new MonthlyTotal("2026-03", 25000, 1));
    }

    @Test
    void topSuppliersOrderedByTotal() {
        threeKnownInvoices();
        for (int k = 1; k <= 11; k++) {
            TestInvoices.invoice()
                    .issuer(String.format("%014d", k), "Fornecedor " + k, "RJ")
                    .item("Item", "11111111", "5102", 1000L * k)
                    .save(invoices);
        }

        var top = queries.topSuppliers(InvoiceFilter.NONE);

        assertThat(top).hasSize(10);
        assertThat(top.get(0)).isEqualTo(new SupplierTotal(ALFA, "Alfa Papéis", "SP", 150000, 2));
        assertThat(top.get(1)).isEqualTo(new SupplierTotal(BETA, "Beta Canetas", "MG", 25000, 1));
        assertThat(top).extracting(SupplierTotal::totalCents).isSortedAccordingTo((a, b) -> Long.compare(b, a));
    }

    @Test
    void topProductsAndNcmSumItemTotals() {
        threeKnownInvoices();

        assertThat(queries.topProducts(InvoiceFilter.NONE))
                .extracting(p -> p.description() + "|" + p.ncm() + "|" + p.totalCents() + "|" + p.itemCount())
                .containsExactly("Papel A4|48025610|110000|2", "Toner|84439933|40000|1", "Caneta|96081000|25000|1");
        assertThat(queries.topNcm(InvoiceFilter.NONE))
                .extracting(n -> n.ncm() + "|" + n.sampleDescription() + "|" + n.totalCents())
                .containsExactly("48025610|Papel A4|110000", "84439933|Toner|40000", "96081000|Caneta|25000");
    }

    @Test
    void cfopDistributionUsesItemTotals() {
        threeKnownInvoices();
        TestInvoices.invoice().item("Serviço", "00000000", "9999", 500).save(invoices);

        assertThat(queries.cfops(InvoiceFilter.NONE))
                .containsExactly(
                        new CfopTotal("5102", "Venda de mercadoria adquirida ou recebida de terceiros", 110000, 2),
                        new CfopTotal("5405", "Venda de mercadoria de terceiros com ST (substituído)", 40000, 1),
                        new CfopTotal(
                                "6102",
                                "Venda de mercadoria adquirida ou recebida de terceiros (interestadual)",
                                25000,
                                1),
                        new CfopTotal("9999", null, 500, 1));
    }

    @Test
    void filtersBySupplierUfAndPeriod() {
        threeKnownInvoices();

        assertThat(queries.summary(new InvoiceFilter(null, null, ALFA, null, null))
                        .invoiceCount())
                .isEqualTo(2);
        Summary mg = queries.summary(new InvoiceFilter(null, null, null, "MG", null));
        assertThat(mg.invoiceCount()).isEqualTo(1);
        assertThat(mg.totalCents()).isEqualTo(25000);
        assertThat(queries.summary(new InvoiceFilter(LocalDate.of(2026, 2, 1), null, null, null, null))
                        .totalCents())
                .isEqualTo(25000);
        assertThat(queries.summary(new InvoiceFilter(null, LocalDate.of(2026, 1, 15), null, null, null))
                        .totalCents())
                .isEqualTo(100000);
        assertThat(queries.cfops(new InvoiceFilter(null, null, null, "MG", null)))
                .extracting(CfopTotal::cfop)
                .containsExactly("6102");
    }

    @Test
    void emptyFilterReturnsZerosWithoutDividingByZero() {
        threeKnownInvoices();
        InvoiceFilter nothing = new InvoiceFilter(null, null, "99999999999999", null, null);

        DashboardResponse response = queries.dashboard(nothing);

        assertThat(response.summary()).isEqualTo(new Summary(0, 0, 0, TaxAmounts.ZERO, 0, 0));
        assertThat(response.monthly()).isEmpty();
        assertThat(response.topSuppliers()).isEmpty();
        assertThat(response.topProducts()).isEmpty();
        assertThat(response.topNcm()).isEmpty();
        assertThat(response.cfops()).isEmpty();
    }

    @Test
    void emptyDatabaseFilterOptions() {
        FilterOptions options = queries.filterOptions();

        assertThat(options.suppliers()).isEmpty();
        assertThat(options.ufs()).isEmpty();
        assertThat(options.minDate()).isNull();
        assertThat(options.maxDate()).isNull();
    }
}
